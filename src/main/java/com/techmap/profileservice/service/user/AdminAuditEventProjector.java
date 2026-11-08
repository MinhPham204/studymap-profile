package com.techmap.profileservice.service.user;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.techmap.profileservice.entity.AdminAuditEvent;
import com.techmap.profileservice.repository.AdminAuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminAuditEventProjector {
    private static final Set<String> ACTIONS = Set.of("CATALOG_PUBLISH", "CATALOG_VISIBILITY",
            "SUPPORT_CASE_CLAIM", "SUPPORT_CASE_NOTE", "SUPPORT_CASE_OUTCOME",
            "ROADMAP_CATEGORY_CREATE", "ROADMAP_CATEGORY_UPDATE", "ROADMAP_CATEGORY_DELETE",
            "ACCOUNT_DEACTIVATE", "INVITATION_CREATE", "INVITATION_RESEND", "INVITATION_REVOKE");
    private static final Set<String> SAFE_FIELDS = Set.of("name", "description", "displayName", "active", "visible",
            "sequence", "amountVnd", "creditAmount", "planCode", "packageCode", "periodUnit", "periodCount",
            "creditsPerPeriod", "storageGb", "maxRoadmaps", "assignedTo", "outcome", "status", "role", "categoryId");
    private final AdminAuditEventRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void project(Map<String, Object> event) {
        String eventId = text(event, "eventId");
        String action = text(event, "action");
        if (eventId == null || action == null || !ACTIONS.contains(action)) return;
        Instant now = Instant.now();
        repository.insertIfAbsent(UUID.randomUUID().toString(), eventId, safeSource(text(event, "source")),
                required(event, "actorId"), required(event, "targetType"), required(event, "targetId"), action,
                safeJson(event.get("before")), safeJson(event.get("after")), safeOutcome(text(event, "outcome")),
                safeError(text(event, "errorCode")), safeCorrelation(text(event, "correlationId") == null
                        ? eventId : text(event, "correlationId")),
                instant(text(event, "occurredAt"), now), now);
    }

    private String safeJson(Object value) {
        if (!(value instanceof Map<?, ?> values)) return null;
        Map<String, Object> allowlisted = new LinkedHashMap<>();
        values.forEach((key, field) -> {
            if (key instanceof String name && SAFE_FIELDS.contains(name)
                    && (field instanceof String || field instanceof Number || field instanceof Boolean)) {
                allowlisted.put(name, field instanceof String text ? text.substring(0, Math.min(text.length(), 500)) : field);
            }
        });
        try { return objectMapper.writeValueAsString(allowlisted); }
        catch (JsonProcessingException ignored) { return "{}"; }
    }

    private String required(Map<String, Object> event, String key) {
        String value = text(event, key);
        return value == null ? "UNKNOWN" : value.substring(0, Math.min(value.length(), 255));
    }
    private String text(Map<String, Object> event, String key) {
        Object value = event.get(key);
        return value instanceof String text && !text.isBlank() ? text.trim() : null;
    }
    private String safeSource(String value) { return Set.of("PROFILE", "PAYMENT", "ROADMAP").contains(value) ? value : "UNKNOWN"; }
    private String safeOutcome(String value) { return Set.of("SUCCESS", "FAILURE", "REJECTED").contains(value) ? value : "UNKNOWN"; }
    private String safeError(String value) { return value != null && value.matches("[A-Z0-9_.-]{1,100}") ? value : null; }
    private String safeCorrelation(String value) {
        return value != null && value.matches("[A-Za-z0-9_.:-]{1,255}") ? value : null;
    }
    private Instant instant(String value, Instant fallback) {
        try { return value == null ? fallback : Instant.parse(value); } catch (RuntimeException ignored) { return fallback; }
    }
}
