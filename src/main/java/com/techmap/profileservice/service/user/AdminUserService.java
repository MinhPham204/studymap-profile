package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.response.AdminUserResponse;
import com.techmap.profileservice.dto.response.AdminAccountAuditResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.entity.AdminAccountAudit;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.repository.AdminAccountAuditRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserService {
    private static final int MAX_PAGE_SIZE = 100;
    private final UserRepository userRepository;
    private final AdminAccountAuditRepository auditRepository;
    private final TokenExchangeService tokenExchangeService;
    private final EntityManager entityManager;
    private final StringRedisTemplate redisTemplate;
    private final AdminAccountAuditWriter auditWriter;
    private final AdminAuditEventProjector auditEventProjector;

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> list(String email, ERole role, EUserStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new AppException(ErrorCode.METHOD_ARGUMENT_NOT_VALID);
        }

        Specification<User> specification = (root, query, builder) -> builder.conjunction();
        if (email != null && !email.isBlank()) {
            String pattern = "%" + email.trim().toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("email")), pattern),
                    builder.like(builder.lower(root.get("username")), pattern),
                    builder.like(builder.lower(root.get("firstName")), pattern),
                    builder.like(builder.lower(root.get("lastName")), pattern)));
        }
        if (role != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("role"), role));
        }
        if (status != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("status"), status));
        }

        Page<User> result = userRepository.findAll(specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("joinAt"), Sort.Order.asc("userId"))));
        return PageResponse.<AdminUserResponse>builder()
                .currentPage(result.getNumber())
                .totalPages(result.getTotalPages())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .data(result.getContent().stream().map(this::toResponse).toList())
                .build();
    }

    @Transactional(readOnly = true)
    public AdminUserResponse get(String userId) {
        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public String status(String userId) {
        return userRepository.findByUserId(userId).map(user -> user.getStatus() == null ? "INVALID" : user.getStatus().name())
                .orElse("UNKNOWN");
    }

    @Transactional
    public AdminUserResponse deactivate(String actorUserId, String targetUserId) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(719304821)").getSingleResult();
        User target = userRepository.findByUserId(targetUserId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        String previousStatus = target.getStatus() == null ? null : target.getStatus().name();
        if (actorUserId.equals(targetUserId)) {
            auditWriter.recordRejected(actorUserId, targetUserId, previousStatus, "SELF_DEACTIVATION_BLOCKED");
            throw new AppException(ErrorCode.ACCESS_DENIED);
        }
        if (target.getStatus() == EUserStatus.REMOVED) {
            return toResponse(target);
        }
        if (target.getRole() == ERole.ADMIN && target.getStatus() == EUserStatus.ACTIVE
                && userRepository.countByRoleAndStatus(ERole.ADMIN, EUserStatus.ACTIVE) <= 1) {
            auditWriter.recordRejected(actorUserId, targetUserId, previousStatus, "LAST_ADMIN_PROTECTED");
            throw new AppException(ErrorCode.ACCESS_DENIED);
        }

        boolean identityDisabled = false;
        try {
            tokenExchangeService.updateUser(target.getUserId(), UserCreationParam.builder().enabled(false).build());
            identityDisabled = true;
            target.setStatus(EUserStatus.REMOVED);
            User saved = userRepository.save(target);
            AdminAccountAudit auditEvent = auditRepository.save(AdminAccountAudit.builder()
                    .actorUserId(actorUserId).targetUserId(targetUserId).action("DEACTIVATE")
                    .previousStatus(previousStatus).resultingStatus(EUserStatus.REMOVED.name())
                    .outcome("SUCCESS").createdAt(java.time.LocalDateTime.now()).build());
            String accountEventId = "profile.account." + auditEvent.getId();
            auditEventProjector.project(Map.ofEntries(
                    Map.entry("eventId", accountEventId), Map.entry("correlationId", accountEventId),
                    Map.entry("source", "PROFILE"), Map.entry("actorId", actorUserId),
                    Map.entry("targetType", "USER"), Map.entry("targetId", targetUserId),
                    Map.entry("action", "ACCOUNT_DEACTIVATE"),
                    Map.entry("before", previousStatus == null ? Map.of() : Map.of("status", previousStatus)),
                    Map.entry("after", Map.of("status", EUserStatus.REMOVED.name())),
                    Map.entry("outcome", "SUCCESS"), Map.entry("occurredAt", Instant.now().toString())));
            entityManager.flush();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        redisTemplate.convertAndSend("user-account-disabled", targetUserId);
                    }
                });
            }
            return toResponse(saved);
        } catch (RuntimeException failure) {
            boolean compensationFailed = false;
            if (identityDisabled) {
                try {
                    tokenExchangeService.enableUser(target.getUserId());
                } catch (RuntimeException compensationError) {
                    compensationFailed = true;
                    log.error("Account deactivation compensation failed for target {}", targetUserId);
                }
            }
            auditWriter.recordFailure(actorUserId, targetUserId, previousStatus,
                    compensationFailed ? "COMPENSATION_FAILED" : "IDENTITY_PROVIDER_FAILURE");
            throw failure;
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAccountAuditResponse> audit(String userId, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new AppException(ErrorCode.METHOD_ARGUMENT_NOT_VALID);
        }
        var result = auditRepository.findByTargetUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        return PageResponse.<AdminAccountAuditResponse>builder()
                .currentPage(result.getNumber()).totalPages(result.getTotalPages())
                .pageSize(result.getSize()).totalElements(result.getTotalElements())
                .data(result.getContent().stream().map(audit -> AdminAccountAuditResponse.builder()
                        .actorUserId(audit.getActorUserId()).targetUserId(audit.getTargetUserId())
                        .action(audit.getAction()).previousStatus(audit.getPreviousStatus())
                        .resultingStatus(audit.getResultingStatus()).outcome(audit.getOutcome())
                        .failureCode(audit.getFailureCode()).createdAt(audit.getCreatedAt()).build()).toList())
                .build();
    }

    private AdminUserResponse toResponse(User user) {
        return AdminUserResponse.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .avatar(user.getAvatar())
                .role(user.getRole())
                .status(user.getStatus())
                .joinAt(user.getJoinAt())
                .build();
    }
}
