package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.request.BulkInvitationValidationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationDeliveryStatusRequest;
import com.techmap.profileservice.dto.response.BulkInvitationValidationResponse;
import com.techmap.profileservice.entity.Invitation;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BulkInvitationValidationTest {
  @Test
  void validationNormalizesAndMarksDuplicateRowsWithoutMutationOrExternalCalls() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    UserRepository users = mock(UserRepository.class);
    IdentityClient identity = mock(IdentityClient.class);
    TokenExchangeService tokenExchange = mock(TokenExchangeService.class);
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    AdminAuditEventProjector audit = mock(AdminAuditEventProjector.class);
    when(users.findAllByEmailIgnoreCaseIn(anyCollection())).thenReturn(List.of());
    when(invitations.findAllByEmailIgnoreCaseIn(anyCollection())).thenReturn(List.of());

    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), identity,
        tokenExchange, mock(EntityManager.class), mock(ErrorNormalizer.class), users, delivery,
        mock(UserMapper.class), audit);
    BulkInvitationValidationRequest request = new BulkInvitationValidationRequest();
    request.setRows(List.of(row(2, "  STUDENT@EXAMPLE.COM ", "student"),
        row(3, "student@example.com", "STUDENT")));

    BulkInvitationValidationResponse result = service.validateBulkInvitations(request);

    assertThat(result.rows()).extracting(BulkInvitationValidationResponse.Row::outcome)
        .containsExactly("ELIGIBLE", "SKIPPED");
    assertThat(result.rows()).extracting(BulkInvitationValidationResponse.Row::email)
        .containsExactly("student@example.com", "student@example.com");
    verify(users).findAllByEmailIgnoreCaseIn(List.of("student@example.com"));
    verify(invitations).findAllByEmailIgnoreCaseIn(List.of("student@example.com"));
    verify(users, never()).save(any());
    verify(invitations, never()).save(any());
    verify(invitations, never()).saveAndFlush(any());
    verifyNoInteractions(identity, tokenExchange, delivery, audit);
  }

  @Test
  void deliveryStatusReadReturnsUnknownForLegacyRowsWithoutMutation() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    UserRepository users = mock(UserRepository.class);
    Invitation legacy = Invitation.builder().id("inv-1").email("legacy@example.com").build();
    when(invitations.findAllById(List.of("inv-1"))).thenReturn(List.of(legacy));
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), mock(IdentityClient.class),
        mock(TokenExchangeService.class), mock(EntityManager.class), mock(ErrorNormalizer.class), users,
        mock(InvitationEmailDeliveryService.class), mock(UserMapper.class), mock(AdminAuditEventProjector.class));
    BulkInvitationDeliveryStatusRequest request = new BulkInvitationDeliveryStatusRequest();
    request.setInvitationIds(List.of("inv-1"));

    var result = service.getBulkDeliveryStatus(request);

    assertThat(result.rows()).singleElement().satisfies(row ->
        assertThat(row.emailDeliveryStatus()).isEqualTo(com.techmap.profileservice.enums.EInvitationEmailStatus.UNKNOWN));
    verify(invitations).findAllById(List.of("inv-1"));
  }

  @Test
  void validationMarksExistingUsersAndUnexpiredInvitationsAsSkippedAndInvalidRolesAsInvalid() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    UserRepository users = mock(UserRepository.class);
    IdentityClient identityClient = mock(IdentityClient.class);
    TokenExchangeService tokenExchange = mock(TokenExchangeService.class);
    InvitationEmailDeliveryService delivery = mock(InvitationEmailDeliveryService.class);
    AdminAuditEventProjector audit = mock(AdminAuditEventProjector.class);
    when(users.findAllByEmailIgnoreCaseIn(anyCollection())).thenReturn(List.of(
        com.techmap.profileservice.entity.User.builder().email("active@example.com").build()));
    when(invitations.findAllByEmailIgnoreCaseIn(anyCollection())).thenReturn(List.of(
        Invitation.builder().email("pending@example.com").status(com.techmap.profileservice.enums.EInvitationStatus.PENDING)
            .expiresAt(java.time.LocalDateTime.now().plusHours(1)).build()));
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), identityClient,
        tokenExchange, mock(EntityManager.class), mock(ErrorNormalizer.class), users,
        delivery, mock(UserMapper.class), audit);
    BulkInvitationValidationRequest request = new BulkInvitationValidationRequest();
    request.setRows(List.of(row(2, "active@example.com", "STUDENT"), row(3, "pending@example.com", "TEACHER"),
        row(4, "bad-role@example.com", "ADMIN")));

    var result = service.validateBulkInvitations(request);

    assertThat(result.rows()).extracting(BulkInvitationValidationResponse.Row::outcome)
        .containsExactly("SKIPPED", "SKIPPED", "INVALID");
    verify(users, never()).save(any());
    verify(invitations, never()).save(any());
    verifyNoInteractions(identityClient, tokenExchange, delivery, audit);
  }

  private BulkInvitationValidationRequest.Row row(int number, String email, String role) {
    BulkInvitationValidationRequest.Row row = new BulkInvitationValidationRequest.Row();
    row.setRowNumber(number);
    row.setEmail(email);
    row.setRole(role);
    return row;
  }
}
