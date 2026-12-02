package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvitationEmailRetryTest {
  @Test
  void retriesAnExistingInviteWithoutProvisioningAnotherIdentity() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    InvitationMapper mapper = mock(InvitationMapper.class);
    IdentityClient identity = mock(IdentityClient.class);
    TokenExchangeService tokenExchange = mock(TokenExchangeService.class);
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    AdminAuditEventProjector audit = mock(AdminAuditEventProjector.class);
    Invitation invitation = Invitation.builder().id("inv-1").email("student@example.com").role(ERole.STUDENT)
        .status(EInvitationStatus.PENDING).expiresAt(LocalDateTime.now().plusHours(1)).tokenHash("old-hash")
        .invitedUserId("existing-id").emailDeliveryStatus(EInvitationEmailStatus.FAILED)
        .emailDeliveryAttemptId("old-attempt").build();
    when(invitations.findById("inv-1")).thenReturn(Optional.of(invitation));
    when(invitations.save(invitation)).thenReturn(invitation);
    when(mapper.toInvitationResponse(invitation)).thenReturn(InvitationResponse.builder().id("inv-1").build());
    InvitationService service = new InvitationService(invitations, mapper, identity, tokenExchange,
        mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class), delivery,
        mock(UserMapper.class), audit);

    service.retryInvitationEmail("inv-1", "admin-1");

    assertThat(invitation.getStatus()).isEqualTo(EInvitationStatus.PENDING);
    assertThat(invitation.getTokenHash()).isNotEqualTo("old-hash");
    assertThat(invitation.getExpiresAt()).isAfter(LocalDateTime.now());
    assertThat(invitation.getEmailDeliveryStatus()).isEqualTo(EInvitationEmailStatus.QUEUED);
    assertThat(invitation.getInvitedUserId()).isEqualTo("existing-id");
    verify(delivery).deliver(any(), any(), any(), any(), any());
    org.mockito.Mockito.verifyNoInteractions(identity, tokenExchange);
  }

  @Test
  void rejectsAcceptedInvitationsBeforeQueueingEmail() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    Invitation invitation = Invitation.builder().id("inv-1").status(EInvitationStatus.ACCEPTED).build();
    when(invitations.findById("inv-1")).thenReturn(Optional.of(invitation));
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), mock(IdentityClient.class),
        mock(TokenExchangeService.class), mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class),
        delivery, mock(UserMapper.class), mock(AdminAuditEventProjector.class));

    assertThatThrownBy(() -> service.retryInvitationEmail("inv-1", "admin-1"))
        .isInstanceOf(AppException.class);
    verify(delivery, never()).deliver(any(), any(), any(), any(), any());
  }

  @Test
  void reissuesExpiredInvitationWithoutCreatingAnotherIdentity() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    InvitationMapper mapper = mock(InvitationMapper.class);
    TokenExchangeService tokens = mock(TokenExchangeService.class);
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    Invitation invitation = Invitation.builder().id("inv-expired").email("student@example.com").role(ERole.STUDENT)
        .status(EInvitationStatus.EXPIRED).expiresAt(LocalDateTime.now().minusHours(1)).tokenHash("old-hash")
        .invitedUserId("existing-id").build();
    when(invitations.findById("inv-expired")).thenReturn(Optional.of(invitation));
    when(invitations.save(invitation)).thenReturn(invitation);
    when(mapper.toInvitationResponse(invitation)).thenReturn(InvitationResponse.builder().id("inv-expired").build());
    InvitationService service = new InvitationService(invitations, mapper, mock(IdentityClient.class), tokens,
        mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class), delivery,
        mock(UserMapper.class), mock(AdminAuditEventProjector.class));

    service.retryInvitationEmail("inv-expired", "admin-1");

    assertThat(invitation.getStatus()).isEqualTo(EInvitationStatus.PENDING);
    assertThat(invitation.getExpiresAt()).isAfter(LocalDateTime.now());
    assertThat(invitation.getTokenHash()).isNotEqualTo("old-hash");
    org.mockito.Mockito.verifyNoInteractions(tokens);
    verify(delivery).deliver(any(), any(), any(), any(), any());
  }

  @Test
  void rejectsRevokedInvitationsBeforeQueueingEmail() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    Invitation invitation = Invitation.builder().id("inv-1").status(EInvitationStatus.REVOKED).build();
    when(invitations.findById("inv-1")).thenReturn(Optional.of(invitation));
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), mock(IdentityClient.class),
        mock(TokenExchangeService.class), mock(EntityManager.class), mock(ErrorNormalizer.class), mock(UserRepository.class),
        delivery, mock(UserMapper.class), mock(AdminAuditEventProjector.class));

    assertThatThrownBy(() -> service.retryInvitationEmail("inv-1", "admin-1"))
        .isInstanceOf(AppException.class);
    verify(delivery, never()).deliver(any(), any(), any(), any(), any());
  }
}
