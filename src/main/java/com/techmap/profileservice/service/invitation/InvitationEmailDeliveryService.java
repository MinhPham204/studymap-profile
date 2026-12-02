package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.InvitationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvitationEmailDeliveryService {
  private final InvitationRepository invitationRepository;
  private final IEmailService emailService;

  @Async
  public void deliver(String invitationId, String attemptId, String recipient, String subject, String html) {
    boolean delivered;
    try {
      emailService.sendHtmlEmailNow(recipient, subject, html);
      delivered = true;
    } catch (RuntimeException failure) {
      delivered = false;
      log.error("Invitation email delivery failed: invitationId={}, attemptId={}", invitationId, attemptId);
    }

    EInvitationEmailStatus finalStatus = delivered ? EInvitationEmailStatus.SENT : EInvitationEmailStatus.FAILED;
    invitationRepository.findById(invitationId).ifPresent(invitation -> {
      if (!attemptId.equals(invitation.getEmailDeliveryAttemptId())) return;
      invitation.setEmailDeliveryStatus(finalStatus);
      invitation.setEmailDeliveryErrorCode(finalStatus == EInvitationEmailStatus.SENT ? null : "SMTP_SEND_FAILED");
      invitation.setEmailSentAt(finalStatus == EInvitationEmailStatus.SENT ? LocalDateTime.now() : null);
      invitationRepository.save(invitation);
    });
  }
}
