package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.entity.AdminAuditEvent;
import com.techmap.profileservice.service.user.AdminAuditQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/operations/audit")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminAuditController {
    private final AdminAuditQueryService queryService;

    public record AuditEvent(String eventId, String source, String actorId, String targetType, String targetId,
                             String action, String beforeJson, String afterJson, String outcome,
                             String errorCode, String correlationId, Instant occurredAt) {}
    public record AuditPage(List<AuditEvent> content, long totalElements, int page, int size, int totalPages, Instant asOf) {}

    @GetMapping
    public ApiResponse<AuditPage> search(@RequestParam(required = false) String actor,
                                        @RequestParam(required = false) String targetType,
                                        @RequestParam(required = false) String target,
                                        @RequestParam(required = false) String action,
                                        @RequestParam(required = false) String outcome,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        var result = queryService.search(actor, targetType, target, action, outcome, from, to, page, size);
        return ApiResponse.<AuditPage>builder().result(new AuditPage(result.content().stream().map(row ->
                new AuditEvent(row.getEventId(), row.getSource(), row.getActorId(), row.getTargetType(), row.getTargetId(),
                        row.getAction(), row.getBeforeJson(), row.getAfterJson(), row.getOutcome(),
                        row.getErrorCode(), row.getCorrelationId(), row.getOccurredAt())).toList(),
                result.totalElements(), result.page(), result.size(), result.totalPages(), result.asOf())).build();
    }
}
