package com.techmap.profileservice.service.user;

import com.techmap.profileservice.entity.AdminAuditEvent;
import com.techmap.profileservice.repository.AdminAuditEventRepository;
import com.techmap.profileservice.controller.AdminAuditController;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuditQueryServiceTest {
    @SuppressWarnings("unchecked")
    @Test
    void returnsFilteredPageWithStableOrderingAndAsOf() {
        AdminAuditEventRepository repository = mock(AdminAuditEventRepository.class);
        AdminAuditEvent event = AdminAuditEvent.builder().eventId("profile.account.1").source("PROFILE")
                .actorId("admin-1").targetType("USER").targetId("user-1").action("ACCOUNT_DEACTIVATE")
                .outcome("SUCCESS").occurredAt(Instant.parse("2026-11-07T00:00:00Z")).build();
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(event), PageRequest.of(2, 10), 31));
        AdminAuditQueryService service = new AdminAuditQueryService(repository);

        var result = service.search(" admin-1 ", "USER", "user-1", "ACCOUNT_DEACTIVATE", "SUCCESS",
                Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-08T00:00:00Z"), 2, 10);

        assertThat(result.totalElements()).isEqualTo(31);
        assertThat(result.content()).containsExactly(event);
        assertThat(result.asOf()).isNotNull();
        verify(repository).findAll(any(Specification.class), org.mockito.ArgumentMatchers.argThat((Pageable pageable) ->
                pageable.getSort().equals(Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")))));
        assertThat(AdminAuditController.class.getAnnotation(PreAuthorize.class).value()).contains("ADMIN");
    }

    @Test
    void rejectsInvalidRangeAndOversizedPage() {
        AdminAuditQueryService service = new AdminAuditQueryService(mock(AdminAuditEventRepository.class));
        assertThatThrownBy(() -> service.search(null, null, null, null, null,
                Instant.parse("2026-11-08T00:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"), 0, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(null, null, null, null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
