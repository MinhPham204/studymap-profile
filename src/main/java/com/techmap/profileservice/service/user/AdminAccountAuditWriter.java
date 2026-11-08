package com.techmap.profileservice.service.user;

import com.techmap.profileservice.entity.AdminAccountAudit;
import com.techmap.profileservice.repository.AdminAccountAuditRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminAccountAuditWriter {
    private final AdminAccountAuditRepository repository;
    private final AdminAuditEventProjector projector;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String actorUserId, String targetUserId, String previousStatus, String failureCode) {
        write(actorUserId, targetUserId, previousStatus, failureCode, "FAILURE");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejected(String actorUserId, String targetUserId, String previousStatus, String errorCode) {
        write(actorUserId, targetUserId, previousStatus, errorCode, "REJECTED");
    }

    private void write(String actorUserId, String targetUserId, String previousStatus, String errorCode, String outcome) {
        AdminAccountAudit saved = repository.save(AdminAccountAudit.builder()
                .actorUserId(actorUserId)
                .targetUserId(targetUserId)
                .action("DEACTIVATE")
                .previousStatus(previousStatus)
                .resultingStatus(previousStatus)
                .outcome(outcome)
                .failureCode(errorCode)
                .createdAt(LocalDateTime.now())
                .build());
        Map<String, Object> event = new HashMap<>();
        String eventId = "profile.account." + saved.getId();
        event.put("eventId", eventId);
        event.put("correlationId", eventId);
        event.put("source", "PROFILE");
        event.put("actorId", actorUserId);
        event.put("targetType", "USER");
        event.put("targetId", targetUserId);
        event.put("action", "ACCOUNT_DEACTIVATE");
        event.put("before", previousStatus == null ? Map.of() : Map.of("status", previousStatus));
        event.put("after", Map.of("status", previousStatus == null ? "UNKNOWN" : previousStatus));
        event.put("outcome", outcome);
        event.put("errorCode", errorCode);
        event.put("occurredAt", Instant.now().toString());
        projector.project(event);
    }
}
