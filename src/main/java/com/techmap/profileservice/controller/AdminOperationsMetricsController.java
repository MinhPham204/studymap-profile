package com.techmap.profileservice.controller;

import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.entity.SubscriptionEmailDelivery;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.SubscriptionEmailDeliveryRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import java.util.List;

import java.time.Instant;
import java.time.LocalDateTime;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/operations/metrics")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminOperationsMetricsController {
    private final UserRepository users;
    private final InvitationRepository invitations;
    private final SubscriptionEmailDeliveryRepository deliveries;

    public record Metrics(long activeUsers, long removedUsers, long bannedUsers,
                          long pendingInvitations, long expiredInvitations,
                          long backgroundJobErrors, Instant asOf, String status) {}
    public record FailedDelivery(String eventId, String status, int attempts, String errorCode,
                                 Instant nextAttemptAt, Instant sentAt) {}

    @GetMapping("/failed-email-deliveries")
    public ApiResponse<FailedDeliveryPage> failedEmailDeliveries(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page request");
        Page<SubscriptionEmailDelivery> result = deliveries.findByLastErrorIsNotNullOrderByNextAttemptAtDesc(
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "nextAttemptAt")));
        List<FailedDelivery> rows = result.getContent().stream().map(d -> new FailedDelivery(d.getEventId(),
                d.getStatus(), d.getAttemptCount(), d.getLastError(), d.getNextAttemptAt(), d.getSentAt())).toList();
        return ApiResponse.<FailedDeliveryPage>builder().result(new FailedDeliveryPage(rows, result.getTotalElements(),
                page, size, result.getTotalPages(), Instant.now())).build();
    }

    public record FailedDeliveryPage(List<FailedDelivery> content, long totalElements, int page, int size,
                                     int totalPages, Instant asOf) {}

    @GetMapping
    public ApiResponse<Metrics> get() {
        LocalDateTime now = LocalDateTime.now();
        long expiredInvitations = invitations.countByStatus(EInvitationStatus.EXPIRED)
                + invitations.countByStatusAndExpiresAtBefore(EInvitationStatus.PENDING, now);
        Metrics metrics = new Metrics(users.countByStatus(EUserStatus.ACTIVE), users.countByStatus(EUserStatus.REMOVED),
                users.countByStatus(EUserStatus.BANED), invitations.countByStatusAndExpiresAtAfter(EInvitationStatus.PENDING, now),
                expiredInvitations, deliveries.countByLastErrorIsNotNull(), Instant.now(), "AVAILABLE");
        return ApiResponse.<Metrics>builder().result(metrics).build();
    }
}
