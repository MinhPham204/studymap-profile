package com.techmap.profileservice.service.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.techmap.profileservice.repository.AdminAuditEventRepository;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.HashMap;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminAuditEventProjectorTest {
    @Test
    void projectsAllowlistedFieldsIdempotentlyAndDropsSecrets() {
        AdminAuditEventRepository repository = mock(AdminAuditEventRepository.class);
        when(repository.insertIfAbsent(any(), org.mockito.ArgumentMatchers.eq("pay-1"), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1, 0);
        var projector = new AdminAuditEventProjector(repository, new ObjectMapper());
        Map<String, Object> event = new HashMap<>();
        event.put("eventId", "pay-1"); event.put("source", "PAYMENT"); event.put("actorId", "admin-1");
        event.put("targetType", "CATALOG"); event.put("targetId", "v2"); event.put("action", "CATALOG_PUBLISH");
        event.put("before", Map.of("sequence", 1, "token", "secret", "description", Map.of("rawPayload", "secret")));
        event.put("after", Map.of("sequence", 2, "rawPayload", "secret", "description", "category details"));
        event.put("outcome", "SUCCESS");
        projector.project(event); projector.project(event);

        ArgumentCaptor<String> before = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> after = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.times(2)).insertIfAbsent(any(), any(), any(), any(),
                any(), any(), any(), before.capture(), after.capture(), any(), any(), any(), any(), any());
        assertThat(before.getAllValues()).allSatisfy(json -> assertThat(json).contains("sequence").doesNotContain("token", "secret"));
        assertThat(after.getAllValues()).allSatisfy(json -> assertThat(json).contains("sequence").doesNotContain("rawPayload", "secret"));
        assertThat(after.getAllValues()).allSatisfy(json -> assertThat(json).contains("category details"));
    }

    @Test
    void preservesUnknownOutcomeInsteadOfClaimingSuccessAndDropsInvalidCorrelation() {
        AdminAuditEventRepository repository = mock(AdminAuditEventRepository.class);
        var projector = new AdminAuditEventProjector(repository, new ObjectMapper());
        Map<String, Object> event = Map.of("eventId", "pay-unknown", "source", "PAYMENT", "actorId", "admin",
                "targetType", "ORDER", "targetId", "1", "action", "SUPPORT_CASE_NOTE",
                "outcome", "unexpected", "correlationId", "secret token value");
        projector.project(event);
        ArgumentCaptor<String> outcome = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> correlation = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(repository).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), outcome.capture(), any(), correlation.capture(), any(), any());
        assertThat(outcome.getValue()).isEqualTo("UNKNOWN");
        assertThat(correlation.getValue()).isNull();
    }

    @Test
    void ignoresUnknownActions() {
        AdminAuditEventRepository repository = mock(AdminAuditEventRepository.class);
        var projector = new AdminAuditEventProjector(repository, new ObjectMapper());
        projector.project(Map.of("eventId", "unknown-1", "action", "REFUND_NOW"));
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    void preservesOriginalTimestampForLateEvents() {
        AdminAuditEventRepository repository = mock(AdminAuditEventRepository.class);
        var projector = new AdminAuditEventProjector(repository, new ObjectMapper());
        projector.project(Map.of("eventId", "late-event", "source", "PAYMENT", "actorId", "admin",
                "targetType", "ORDER", "targetId", "1", "action", "SUPPORT_CASE_NOTE",
                "outcome", "SUCCESS", "occurredAt", "2026-11-01T10:15:30Z"));

        org.mockito.Mockito.verify(repository).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.eq(java.time.Instant.parse("2026-11-01T10:15:30Z")), any());
    }
}
