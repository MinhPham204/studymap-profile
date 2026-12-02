package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.enums.EInvitationStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvitationServiceAdminExpiryTest {
    @Test
    void expiredFilterUsesEffectiveExpiryQueryIncludingPendingRecords() {
        InvitationRepository invitations = mock(InvitationRepository.class);
        when(invitations.findAllExpiredForAdmin(eq(null), any(), any())).thenReturn(new PageImpl<>(java.util.List.of()));
        var service = new InvitationService(invitations, mock(InvitationMapper.class), mock(IdentityClient.class),
                mock(TokenExchangeService.class), mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class),
                mock(InvitationEmailDeliveryService.class), mock(UserMapper.class), mock(com.techmap.profileservice.service.user.AdminAuditEventProjector.class));
        var page = service.listInvitations(EInvitationStatus.EXPIRED, null, 0, 20);
        assertThat(page.getTotalElements()).isZero();
        verify(invitations).findAllExpiredForAdmin(eq(null), any(), eq(PageRequest.of(0, 20)));
    }

    @Test
    void pendingFilterExcludesExpiredPendingRecords() {
        InvitationRepository invitations = mock(InvitationRepository.class);
        when(invitations.findAllPendingForAdmin(eq("person"), any(java.time.LocalDateTime.class), any(org.springframework.data.domain.Pageable.class))).thenReturn(new PageImpl<>(java.util.List.of()));
        var service = new InvitationService(invitations, mock(InvitationMapper.class), mock(IdentityClient.class),
                mock(TokenExchangeService.class), mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class),
                mock(InvitationEmailDeliveryService.class), mock(UserMapper.class), mock(com.techmap.profileservice.service.user.AdminAuditEventProjector.class));
        service.listInvitations(EInvitationStatus.PENDING, " person ", 0, 10);
        verify(invitations).findAllPendingForAdmin(eq("person"), any(), eq(PageRequest.of(0, 10)));
    }
}
