package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.identity.request.AssignRoleParam;
import com.techmap.profileservice.dto.identity.request.Credential;
import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.request.AcceptInvitationOAuthRequest;
import com.techmap.profileservice.dto.request.AcceptInvitationRequest;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationValidationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationDeliveryStatusRequest;
import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.dto.response.BulkInvitationValidationResponse;
import com.techmap.profileservice.dto.response.BulkInvitationDeliveryStatusResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.ValidateTokenResponse;
import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.EGender;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import com.techmap.profileservice.utils.InvitationTokenUtils;
import jakarta.persistence.EntityManager;
import feign.FeignException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.Objects;
import java.util.Locale;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InvitationService implements IInvitationService {
  InvitationRepository invitationRepository;
  InvitationMapper invitationMapper;
  IdentityClient identityClient;
  TokenExchangeService tokenExchangeService;
  EntityManager entityManager;
  ErrorNormalizer errorNormalizer;
  UserRepository userRepository;
  InvitationEmailDeliveryService invitationEmailDeliveryService;
  UserMapper userMapper;
  AdminAuditEventProjector auditEventProjector;

  @Value("${idp.client-id}")
  @NonFinal
  String clientId;

  @Value("${idp.client-secret}")
  @NonFinal
  String clientSecret;

  @Override
  @Transactional
  public InvitationResponse createInvitation(CreateInvitationRequest request, String createdBy) {
    // check role
    validateInvitableRole(request.getRole());

    String normalizedEmail = normalizeEmail(request.getEmail());
    entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtextextended(:normalizedEmail, 0))")
        .setParameter("normalizedEmail", normalizedEmail)
        .getSingleResult();
    if (userRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
      throw new AppException(ErrorCode.EMAIL_EXISTED);
    }

    // find duplicate email
    LocalDateTime now = LocalDateTime.now();
    Invitation pending = invitationRepository.findFirstByEmailIgnoreCaseAndStatus(
        normalizedEmail, EInvitationStatus.PENDING).orElse(null);
    if (pending != null) {
      if (pending.getExpiresAt() != null && pending.getExpiresAt().isAfter(now)) {
        throw new AppException(ErrorCode.INVITATION_ALREADY_EXISTS);
      }
      markExpired(pending);
    }

    // generate token and set expire time
    String rawToken = InvitationTokenUtils.generateToken();
    String tokenHash = InvitationTokenUtils.sha256(rawToken);
    LocalDateTime expiresAt = now.plusHours(24);
    String invitedUserId = provisionInvitedIdentity(normalizedEmail, request.getRole());

    Invitation invitation = Invitation.builder()
        .email(normalizedEmail)
        .role(request.getRole())
        .status(EInvitationStatus.PENDING)
        .tokenHash(tokenHash)
        .expiresAt(expiresAt)
        .createdBy(createdBy)
        .invitedUserId(invitedUserId)
        .emailDeliveryStatus(EInvitationEmailStatus.QUEUED)
        .emailDeliveryAttemptId(UUID.randomUUID().toString())
        .build();

    Invitation savedInvitation;
    try {
      savedInvitation = invitationRepository.saveAndFlush(invitation);
    } catch (RuntimeException persistenceFailure) {
      boolean compensationFailed = false;
      try {
        tokenExchangeService.deleteUser(invitedUserId);
      } catch (RuntimeException cleanupFailure) {
        compensationFailed = true;
        log.warn("Could not remove provisioned identity after invitation persistence failure");
      }
      if (compensationFailed) throw new AppException(ErrorCode.INVITATION_COMPENSATION_FAILED);
      throw persistenceFailure;
    }

    queueEmailAfterCommit(savedInvitation, rawToken);
    projectInvitation(savedInvitation, createdBy, "INVITATION_CREATE", null);

//    InvitationEventMessage invitationEvent = InvitationEventMessage.builder()
//        .email(savedInvitation.getEmail())
//        .role(savedInvitation.getRole())
//        .token(rawToken)
//        .expiresAt(savedInvitation.getExpiresAt())
//        .originService("profile-service")
//        .templateKey("INVITATION_CREATED")
//        .build();

//    notificationStreamPublisher.publish(
//        NotificationEventMessage.builder()
//            .templateKey(invitationEvent.getTemplateKey())
//            .originService(invitationEvent.getOriginService())
//            .receiverUserId(savedInvitation.getInvitedUserId())
//            .referenceType("INVITATION")
//            .referenceId(savedInvitation.getId())
//            .metadata(Map.of(
//                "email", invitationEvent.getEmail(),
//                "role", invitationEvent.getRole().name(),
//                "token", invitationEvent.getToken(),
//                "expiresAt", invitationEvent.getExpiresAt().toString()))
//            .build());

    return invitationMapper.toInvitationResponse(savedInvitation);
  }

  @Override
  @Transactional
  public ValidateTokenResponse validateToken(String token) {
    Invitation invitation = getInvitationByRawToken(token);
    ensurePendingAndNotExpired(invitation);

    return ValidateTokenResponse.builder()
        .valid(true)
        .email(invitation.getEmail())
        .role(invitation.getRole())
        .expiresAt(invitation.getExpiresAt())
        .build();
  }

  @Override
  @Transactional
  public void acceptInvitation(AcceptInvitationRequest request) {
    Invitation invitation = getInvitationByRawToken(request.getToken());
    ensurePendingAndNotExpired(invitation);

    String invitedUserId = ensureInvitedIdentity(invitation);
    updateInvitedIdentityForPasswordAccept(invitedUserId, request, invitation.getEmail());
    setPassword(invitedUserId, request.getPassword());
    enableInvitedIdentity(invitedUserId);
    createLocalUserIfAbsent(
        invitation,
        request.getFirstName(),
        request.getLastName(),
        request.getGender(),
        request.getUsername(),
        invitation.getEmail());

    invitation.setStatus(EInvitationStatus.ACCEPTED);
    invitation.setAcceptedAt(LocalDateTime.now());
    invitationRepository.save(invitation);
  }


  @Override
  @Transactional
  public void acceptInvitationOAuth(AcceptInvitationOAuthRequest request, String authenticatedUserId) {
    Invitation invitation = getInvitationByRawToken(request.getToken());
    ensurePendingAndNotExpired(invitation);

    if (!Objects.equals(invitation.getInvitedUserId(), authenticatedUserId)) {
      throw new AppException(ErrorCode.ACCESS_DENIED);
    }

    enableInvitedIdentity(invitation.getInvitedUserId());

    Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    String email = jwt.getClaimAsString("email");
    String firstName = firstNonBlank(
        request.getFirstName(),
        jwt.getClaimAsString("given_name"));
    String lastName = firstNonBlank(
        request.getLastName(),
        jwt.getClaimAsString("family_name"));

    createLocalUserIfAbsent(
        invitation,
        firstName,
        lastName,
        request.getGender(),
        jwt.getClaimAsString("preferred_username"),
        firstNonBlank(email, invitation.getEmail()));

    invitation.setStatus(EInvitationStatus.ACCEPTED);
    invitation.setAcceptedAt(LocalDateTime.now());
    invitationRepository.save(invitation);
  }

  @Override
  @Transactional
  public void revokeInvitation(String invitationId, String revokedBy) {
    Invitation invitation = invitationRepository.findById(invitationId)
        .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));

    if (invitation.getStatus() != EInvitationStatus.PENDING) {
      throw new AppException(ErrorCode.INVITATION_REVOKED);
    }

    if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
      markExpired(invitation);
      throw new AppException(ErrorCode.INVITATION_EXPIRED);
    }

    invitation.setStatus(EInvitationStatus.REVOKED);
    invitation.setRevokedAt(LocalDateTime.now());
    invitation.setRevokedBy(revokedBy);
    invitationRepository.save(invitation);
    projectInvitation(invitation, revokedBy, "INVITATION_REVOKE", EInvitationStatus.PENDING.name());
  }

  @Override
  @Transactional
  public InvitationResponse resendInvitation(String invitationId, String resendBy) {
    return retryInvitationEmail(invitationId, resendBy);
  }

  @Override
  @Transactional
  public InvitationResponse retryInvitationEmail(String invitationId, String retryBy) {
    Invitation invitation = invitationRepository.findById(invitationId)
        .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));
    if (invitation.getStatus() == EInvitationStatus.ACCEPTED) {
      throw new AppException(ErrorCode.INVITATION_ALREADY_ACCEPTED);
    }
    if (invitation.getStatus() == EInvitationStatus.REVOKED) {
      throw new AppException(ErrorCode.INVITATION_REVOKED);
    }

    LocalDateTime now = LocalDateTime.now();
    boolean expired = invitation.getStatus() == EInvitationStatus.EXPIRED
        || invitation.getStatus() == EInvitationStatus.PENDING
            && (invitation.getExpiresAt() == null || !invitation.getExpiresAt().isAfter(now));
    String rawToken = InvitationTokenUtils.generateToken();
    invitation.setTokenHash(InvitationTokenUtils.sha256(rawToken));
    invitation.setExpiresAt(now.plusHours(24));
    invitation.setStatus(EInvitationStatus.PENDING);
    invitation.setCreatedBy(retryBy);
    invitation.setEmailDeliveryStatus(EInvitationEmailStatus.QUEUED);
    invitation.setEmailDeliveryErrorCode(null);
    invitation.setEmailSentAt(null);
    invitation.setEmailDeliveryAttemptId(UUID.randomUUID().toString());
    Invitation saved = invitationRepository.save(invitation);
    projectInvitation(saved, retryBy, "INVITATION_RESEND", expired ? EInvitationStatus.EXPIRED.name() : EInvitationStatus.PENDING.name());
    queueEmailAfterCommit(saved, rawToken);
    return invitationMapper.toInvitationResponse(saved);
  }
  @Override
  @Transactional(readOnly = true)
  public PageResponse<InvitationResponse> listInvitations(EInvitationStatus status, String email, int page, int size) {
    PageRequest pageRequest = PageRequest.of(page, size);
    String normalizedEmail = emptyToNull(email);
    Page<Invitation> resultPage = status == EInvitationStatus.EXPIRED
        ? invitationRepository.findAllExpiredForAdmin(normalizedEmail, LocalDateTime.now(), pageRequest)
        : status == EInvitationStatus.PENDING
            ? invitationRepository.findAllPendingForAdmin(normalizedEmail, LocalDateTime.now(), pageRequest)
            : invitationRepository.findAllWithFilters(status, normalizedEmail, pageRequest);

    List<InvitationResponse> data = resultPage.getContent()
        .stream()
        .map(invitationMapper::toInvitationResponse)
        .toList();

    return PageResponse.<InvitationResponse>builder()
        .currentPage(resultPage.getNumber())
        .totalPages(resultPage.getTotalPages())
        .pageSize(resultPage.getSize())
        .totalElements(resultPage.getTotalElements())
        .data(data)
        .build();
  }

  @Override
  @Transactional(readOnly = true)
  public BulkInvitationValidationResponse validateBulkInvitations(BulkInvitationValidationRequest request) {
    List<BulkInvitationValidationRequest.Row> input = request == null || request.getRows() == null
        ? List.of() : request.getRows();
    if (input.isEmpty() || input.size() > 2000) {
      throw new AppException(ErrorCode.METHOD_ARGUMENT_NOT_VALID);
    }
    List<String> normalizedEmails = input.stream().map(row -> normalizeEmail(row.getEmail()))
        .filter(email -> !email.isBlank()).distinct().toList();
    Map<String, User> users = userRepository.findAllByEmailIgnoreCaseIn(normalizedEmails).stream()
        .collect(Collectors.toMap(user -> normalizeEmail(user.getEmail()), user -> user, (first, ignored) -> first));
    Map<String, List<Invitation>> invitations = invitationRepository.findAllByEmailIgnoreCaseIn(normalizedEmails)
        .stream().collect(Collectors.groupingBy(invitation -> normalizeEmail(invitation.getEmail())));
    Map<String, List<Integer>> rowsByEmail = new HashMap<>();
    for (int index = 0; index < input.size(); index++) {
      String email = normalizeEmail(input.get(index).getEmail());
      if (!email.isBlank()) rowsByEmail.computeIfAbsent(email, ignored -> new java.util.ArrayList<>()).add(index);
    }

    List<BulkInvitationValidationResponse.Row> rows = new java.util.ArrayList<>();
    LocalDateTime now = LocalDateTime.now();
    for (int index = 0; index < input.size(); index++) {
      BulkInvitationValidationRequest.Row row = input.get(index);
      String email = normalizeEmail(row.getEmail());
      String role = row.getRole() == null ? "" : row.getRole().trim().toUpperCase(Locale.ROOT);
      String outcome = "ELIGIBLE";
      String errorCode = null;
      String message = "Ready to invite.";
      if (email.isBlank() || email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
        outcome = "INVALID"; errorCode = "INVITATION_EMAIL_INVALID"; message = "Enter a valid email address.";
      } else if (!role.equals(ERole.STUDENT.name()) && !role.equals(ERole.TEACHER.name())) {
        outcome = "INVALID"; errorCode = "INVITATION_INVALID_ROLE"; message = "Role must be STUDENT or TEACHER.";
      } else if (rowsByEmail.getOrDefault(email, List.of()).size() > 1) {
        List<Integer> indexes = rowsByEmail.get(email);
        boolean conflicting = indexes.stream().map(i -> input.get(i).getRole() == null ? ""
            : input.get(i).getRole().trim().toUpperCase(Locale.ROOT)).distinct().count() > 1;
        if (conflicting) {
          outcome = "CONFLICT"; errorCode = "INVITATION_ROLE_CONFLICT"; message = "This email has conflicting roles in the file.";
        } else if (index != indexes.get(0)) {
          outcome = "SKIPPED"; errorCode = "INVITATION_DUPLICATE_IN_FILE"; message = "A previous row already contains this email.";
        }
      }
      if (outcome.equals("ELIGIBLE") && users.containsKey(email)) {
        outcome = "SKIPPED"; errorCode = "EMAIL_EXISTED"; message = "An account already exists for this email.";
      }
      if (outcome.equals("ELIGIBLE")) {
        Invitation pending = invitations.getOrDefault(email, List.of()).stream()
            .filter(item -> item.getStatus() == EInvitationStatus.PENDING && item.getExpiresAt() != null
                && item.getExpiresAt().isAfter(now)).findFirst().orElse(null);
        if (pending != null) {
          outcome = "SKIPPED"; errorCode = "INVITATION_ALREADY_EXISTS"; message = "A valid invitation already exists.";
        }
      }
      rows.add(new BulkInvitationValidationResponse.Row(row.getRowNumber(), email, role, outcome, errorCode, message));
    }
    return new BulkInvitationValidationResponse(List.copyOf(rows));
  }

  @Override
  @Transactional(readOnly = true)
  public BulkInvitationDeliveryStatusResponse getBulkDeliveryStatus(BulkInvitationDeliveryStatusRequest request) {
    List<String> ids = request == null || request.getInvitationIds() == null ? List.of() : request.getInvitationIds();
    if (ids.isEmpty() || ids.size() > 2000) {
      throw new AppException(ErrorCode.METHOD_ARGUMENT_NOT_VALID);
    }
    List<BulkInvitationDeliveryStatusResponse.Row> rows = java.util.stream.StreamSupport
        .stream(invitationRepository.findAllById(ids).spliterator(), false)
        .map(invitation -> new BulkInvitationDeliveryStatusResponse.Row(
            invitation.getId(), invitation.getStatus(),
            invitation.getEmailDeliveryStatus() == null ? EInvitationEmailStatus.UNKNOWN : invitation.getEmailDeliveryStatus(),
            invitation.getEmailDeliveryErrorCode(), invitation.getExpiresAt()))
        .toList();
    return new BulkInvitationDeliveryStatusResponse(rows);
  }

  private String normalizeEmail(String email) {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }

  private void queueEmailAfterCommit(Invitation invitation, String rawToken) {
    String attemptId = invitation.getEmailDeliveryAttemptId();
    String content = invitationEmailContent(rawToken);
    Runnable delivery = () -> invitationEmailDeliveryService.deliver(
        invitation.getId(), attemptId, invitation.getEmail(), "🎉 You're invited to Roadmap App", content);
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override public void afterCommit() { delivery.run(); }
      });
    } else {
      delivery.run();
    }
  }

  private String invitationEmailContent(String rawToken) {
    String inviteLink = "https://roadmap.memap.id.vn/invite?token=" + rawToken;
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <title>You're invited</title>
        </head>
        <body style="font-family: Arial, sans-serif; background-color:#f6f8fb; padding:20px;">
          <div style="max-width:600px; margin:auto; background:#ffffff; padding:30px; border-radius:12px; box-shadow:0 2px 10px rgba(0,0,0,0.05);">
            <h2 style="color:#333;">🎉 You're invited to join Roadmap App</h2>
            <p style="font-size:14px; color:#555;">
              You have been invited to join our platform. Click the button below to accept the invitation and set up your account.
            </p>
            <div style="text-align:center; margin:30px 0;">
              <a href="%s"
                 style="background:#4f46e5; color:#fff; padding:12px 24px; text-decoration:none;
                        border-radius:8px; font-weight:bold; display:inline-block;">
                Accept Invitation
              </a>
            </div>
            <p style="font-size:12px; color:#888;">
              If the button doesn't work, copy and paste this link into your browser:
            </p>
            <p style="font-size:12px; word-break:break-all; color:#4f46e5;">
              %s
            </p>
            <hr style="margin:20px 0; border:none; border-top:1px solid #eee;" />
            <p style="font-size:11px; color:#aaa;">
              This link will expire in 24 hours. If you did not expect this email, you can ignore it.
            </p>
          </div>
        </body>
        </html>
        """.formatted(inviteLink, inviteLink);
  }

  private void projectInvitation(Invitation invitation, String actor, String action, String previousStatus) {
    Map<String, Object> event = new HashMap<>();
    String eventId = "profile.invitation." + invitation.getId() + "." + action + "." + UUID.randomUUID();
    event.put("eventId", eventId);
    event.put("correlationId", eventId);
    event.put("source", "PROFILE"); event.put("actorId", actor); event.put("targetType", "INVITATION");
    event.put("targetId", invitation.getId()); event.put("action", action);
    event.put("before", previousStatus == null ? Map.of() : Map.of("status", previousStatus));
    event.put("after", Map.of("status", invitation.getStatus().name(), "role", invitation.getRole().name()));
    event.put("outcome", "SUCCESS"); event.put("occurredAt", Instant.now().toString());
    auditEventProjector.project(event);
  }

  private Invitation getInvitationByRawToken(String token) {
    String tokenHash = InvitationTokenUtils.sha256(token);
    return invitationRepository.findByTokenHash(tokenHash)
        .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));
  }

  private void ensurePendingAndNotExpired(Invitation invitation) {
    if (invitation.getStatus() == EInvitationStatus.ACCEPTED) {
      throw new AppException(ErrorCode.INVITATION_ALREADY_ACCEPTED);
    }
    if (invitation.getStatus() == EInvitationStatus.REVOKED) {
      throw new AppException(ErrorCode.INVITATION_REVOKED);
    }
    if (invitation.getStatus() != EInvitationStatus.PENDING) {
      throw new AppException(ErrorCode.INVITATION_NOT_FOUND);
    }

    if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
      markExpired(invitation);
      throw new AppException(ErrorCode.INVITATION_EXPIRED);
    }
  }

  private void markExpired(Invitation invitation) {
    invitation.setStatus(EInvitationStatus.EXPIRED);
    invitationRepository.save(invitation);
  }

  private void validateInvitableRole(ERole role) {
    if (role != ERole.TEACHER && role != ERole.STUDENT) {
      throw new AppException(ErrorCode.INVITATION_INVALID_ROLE);
    }
  }

  private String provisionInvitedIdentity(String email, ERole role) {
    String token = null;
    String createdUserId = null;
    try {
      token = tokenExchangeService.getAccessTokenForClient(TokenClientExchangeParamRequest.builder()
          .grant_type("client_credentials")
          .client_id(clientId)
          .client_secret(clientSecret)
          .build());

      RoleResponse roleResponse = identityClient.getRoleByName("Bearer " + token, role.name()).getBody();
      if (roleResponse == null) {
        throw new AppException(ErrorCode.INVITATION_INVALID_ROLE);
      }

      ResponseEntity<?> createResponse = tokenExchangeService.createUser(
          UserCreationParam.builder()
              .username(email)
              .email(email)
              .enabled(true)
              .emailVerified(true)
              .build());

      createdUserId = extractUserId(createResponse);
      if (createdUserId == null || createdUserId.isBlank()) {
        throw new AppException(ErrorCode.INVITATION_COMPENSATION_FAILED);
      }

      identityClient.assignRoleForUser(
          "Bearer " + token,
          createdUserId,
          List.of(new AssignRoleParam(roleResponse.getId(), roleResponse.getName())));

      return createdUserId;
    } catch (FeignException exception) {
      boolean compensationFailed = false;
      if (createdUserId != null && token != null) {
        try {
          identityClient.deleteUser("Bearer " + token, createdUserId);
        } catch (RuntimeException cleanupFailure) {
          compensationFailed = true;
          log.warn("Could not remove partially provisioned invitation identity");
        }
      }
      if (compensationFailed) throw new AppException(ErrorCode.INVITATION_COMPENSATION_FAILED);
      throw errorNormalizer.handleKeyCloakException(exception);
    } catch (RuntimeException failure) {
      boolean compensationFailed = false;
      if (createdUserId != null && token != null) {
        try {
          identityClient.deleteUser("Bearer " + token, createdUserId);
        } catch (RuntimeException cleanupFailure) {
          compensationFailed = true;
          log.warn("Could not remove partially provisioned invitation identity");
        }
      }
      if (compensationFailed) throw new AppException(ErrorCode.INVITATION_COMPENSATION_FAILED);
      throw failure;
    }
  }

  private String ensureInvitedIdentity(Invitation invitation) {
    if (invitation.getInvitedUserId() != null && !invitation.getInvitedUserId().isBlank()) {
      return invitation.getInvitedUserId();
    }

    String invitedUserId = provisionInvitedIdentity(invitation.getEmail(), invitation.getRole());
    invitation.setInvitedUserId(invitedUserId);
    invitationRepository.save(invitation);
    return invitedUserId;
  }

  private void updateInvitedIdentityForPasswordAccept(
      String userId,
      AcceptInvitationRequest request,
      String email) {
    try {
      tokenExchangeService.updateUser(
          userId,
          UserCreationParam.builder()
              .username(request.getUsername())
              .firstName(request.getFirstName())
              .lastName(request.getLastName())
              .email(email)
              .enabled(true)
              .emailVerified(false)
              .build());
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void enableInvitedIdentity(String userId) {
    try {
      tokenExchangeService.enableUser(userId);
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void setPassword(String userId, String password) {
    try {
      String token = tokenExchangeService.getAccessTokenForClient(TokenClientExchangeParamRequest.builder()
          .grant_type("client_credentials")
          .client_id(clientId)
          .client_secret(clientSecret)
          .build());

      identityClient.resetPassword(
          "Bearer " + token,
          userId,
          Credential.builder()
              .type("password")
              .temporary(false)
              .value(password)
              .build());
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void createLocalUserIfAbsent(
      Invitation invitation,
      String firstName,
      String lastName,
      EGender gender,
      String preferredUsername,
      String email) {
    if (userRepository.findByUserId(invitation.getInvitedUserId()).isPresent()) {
      return;
    }

    String baseUsername = firstNonBlank(preferredUsername, extractEmailPrefix(invitation.getEmail()));
    String username = generateUniqueUsername(baseUsername);

    User user = User.builder()
        .userId(invitation.getInvitedUserId())
        .username(username)
        .email(email)
        .firstName(firstName)
        .lastName(lastName)
        .gender(gender)
        .status(EUserStatus.ACTIVE)
        .role(invitation.getRole())
        .joinAt(LocalDateTime.now())
        .build();

    userRepository.save(user);
  }

  private String generateUniqueUsername(String baseUsername) {
    String normalized = baseUsername == null || baseUsername.isBlank() ? "invited-user" : baseUsername;
    if (!userRepository.existsByUsername(normalized)) {
      return normalized;
    }

    for (int suffix = 1; suffix <= 1000; suffix++) {
      String candidate = normalized + suffix;
      if (!userRepository.existsByUsername(candidate)) {
        return candidate;
      }
    }

    throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION);
  }

  private String extractUserId(ResponseEntity<?> response) {
    String location = response.getHeaders().getFirst("Location");
    if (location == null || location.isBlank()) {
      throw new AppException(ErrorCode.INVITATION_COMPENSATION_FAILED);
    }
    String[] split = location.split("/");
    return split[split.length - 1];
  }

  private String firstNonBlank(String first, String second) {
    if (first != null && !first.isBlank()) {
      return first;
    }
    if (second != null && !second.isBlank()) {
      return second;
    }
    return null;
  }

  private String extractEmailPrefix(String email) {
    int atIndex = email.indexOf('@');
    if (atIndex <= 0) {
      return email;
    }
    return email.substring(0, atIndex);
  }

  private String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
