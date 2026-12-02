package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.InvitationRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

class InvitationEmailDeliveryServiceTest {
  @Test
  void recordsSmtpFailureWithoutRemovingInvitation() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    IEmailService emailService = mock(IEmailService.class);
    Invitation invitation = Invitation.builder().emailDeliveryAttemptId("attempt-1").build();
    when(invitations.findById("inv-1")).thenReturn(Optional.of(invitation));
    doThrow(new IllegalStateException("smtp unavailable"))
        .when(emailService).sendHtmlEmailNow("student@example.com", "Invite", "<p>Invite</p>");
    InvitationEmailDeliveryService service = new InvitationEmailDeliveryService(invitations, emailService);

    service.deliver("inv-1", "attempt-1", "student@example.com", "Invite", "<p>Invite</p>");

    org.assertj.core.api.Assertions.assertThat(invitation.getEmailDeliveryStatus())
        .isEqualTo(EInvitationEmailStatus.FAILED);
    org.assertj.core.api.Assertions.assertThat(invitation.getEmailDeliveryErrorCode()).isEqualTo("SMTP_SEND_FAILED");
    verify(invitations).save(invitation);
  }

  @Test
  void ignoresStaleAttemptCompletion() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    IEmailService emailService = mock(IEmailService.class);
    Invitation invitation = Invitation.builder().emailDeliveryAttemptId("attempt-2").build();
    when(invitations.findById("inv-1")).thenReturn(Optional.of(invitation));
    InvitationEmailDeliveryService service = new InvitationEmailDeliveryService(invitations, emailService);

    service.deliver("inv-1", "attempt-1", "student@example.com", "Invite", "<p>Invite</p>");

    verify(emailService).sendHtmlEmailNow("student@example.com", "Invite", "<p>Invite</p>");
    verify(invitations, never()).save(invitation);
  }
}
