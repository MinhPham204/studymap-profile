package com.techmap.profileservice.controller;

import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.SubscriptionEmailDeliveryRepository;
import com.techmap.profileservice.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminOperationsMetricsControllerTest {
    @Test
    void reportsPersistedCountsAndRequiresAdmin() {
        UserRepository users = mock(UserRepository.class);
        InvitationRepository invitations = mock(InvitationRepository.class);
        SubscriptionEmailDeliveryRepository deliveries = mock(SubscriptionEmailDeliveryRepository.class);
        when(users.countByStatus(EUserStatus.ACTIVE)).thenReturn(8L);
        when(users.countByStatus(EUserStatus.REMOVED)).thenReturn(2L);
        when(users.countByStatus(EUserStatus.BANED)).thenReturn(1L);
        when(invitations.countByStatusAndExpiresAtAfter(org.mockito.ArgumentMatchers.eq(EInvitationStatus.PENDING),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(3L);
        when(invitations.countByStatus(EInvitationStatus.EXPIRED)).thenReturn(4L);
        when(invitations.countByStatusAndExpiresAtBefore(org.mockito.ArgumentMatchers.eq(EInvitationStatus.PENDING),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(1L);
        when(deliveries.countByLastErrorIsNotNull()).thenReturn(5L);

        var metrics = new AdminOperationsMetricsController(users, invitations, deliveries).get().getResult();
        assertThat(metrics.activeUsers()).isEqualTo(8);
        assertThat(metrics.pendingInvitations()).isEqualTo(3);
        assertThat(metrics.expiredInvitations()).isEqualTo(5);
        assertThat(metrics.backgroundJobErrors()).isEqualTo(5);
        assertThat(metrics.asOf()).isNotNull();
        assertThat(AdminOperationsMetricsController.class.getAnnotation(
                org.springframework.security.access.prepost.PreAuthorize.class).value()).contains("ADMIN");
    }
}
