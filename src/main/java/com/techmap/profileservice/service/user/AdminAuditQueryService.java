package com.techmap.profileservice.service.user;

import com.techmap.profileservice.entity.AdminAuditEvent;
import com.techmap.profileservice.repository.AdminAuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminAuditQueryService {
    private static final int MAX_SIZE = 100;
    private final AdminAuditEventRepository repository;

    public record AuditPage(List<AdminAuditEvent> content, long totalElements, int page, int size,
                           int totalPages, Instant asOf) {}

    @Transactional(readOnly = true)
    public AuditPage search(String actor, String targetType, String target, String action, String outcome,
                            Instant from, Instant to, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_SIZE || (from != null && to != null && from.isAfter(to))) {
            throw new IllegalArgumentException("Invalid audit query");
        }
        List<Specification<AdminAuditEvent>> filters = new ArrayList<>();
        exact(filters, "actorId", actor);
        exact(filters, "targetType", targetType);
        exact(filters, "targetId", target);
        exact(filters, "action", action);
        exact(filters, "outcome", outcome);
        if (from != null) filters.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
        if (to != null) filters.add((root, query, cb) -> cb.lessThanOrEqualTo(root.get("occurredAt"), to));
        Specification<AdminAuditEvent> spec = filters.stream().reduce(Specification.where(null), Specification::and);
        Page<AdminAuditEvent> result = repository.findAll(spec, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"))));
        return new AuditPage(result.getContent(), result.getTotalElements(), page, size, result.getTotalPages(), Instant.now());
    }

    private void exact(List<Specification<AdminAuditEvent>> filters, String field, String value) {
        if (value != null && !value.isBlank()) {
            String normalized = value.trim();
            filters.add((root, query, cb) -> cb.equal(root.get(field), normalized));
        }
    }
}
