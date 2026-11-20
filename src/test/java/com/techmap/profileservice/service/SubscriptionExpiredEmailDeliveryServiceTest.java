package com.techmap.profileservice.service;

import com.techmap.profileservice.entity.SubscriptionEmailDelivery;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.dto.message.SubscriptionExpiredEvent;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.SubscriptionEmailDeliveryRepository;
import com.techmap.profileservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubscriptionExpiredEmailDeliveryServiceTest {
    @Mock SubscriptionEmailDeliveryRepository deliveryRepository;
    @Mock UserRepository userRepository;
    @Mock IEmailService emailService;

    @Test
    void sendsOneEmailAndMarksTheStableEventSent() {
        setupDeliveryStore();
        when(userRepository.findByUserId("user-1")).thenReturn(Optional.of(
                User.builder().userId("user-1").email("student@example.test").firstName("Study").build()));
        var service = service();

        service.deliver(event());
        service.deliver(event());

        verify(emailService, times(1)).sendHtmlEmailNow(eq("student@example.test"),
                eq("Your StudyMap PRO plan has expired"), contains("/billing"));
        ArgumentCaptor<SubscriptionEmailDelivery> captor = ArgumentCaptor.forClass(SubscriptionEmailDelivery.class);
        verify(deliveryRepository, times(2)).saveAndFlush(captor.capture());
        assertThat(captor.getAllValues().getLast().getStatus()).isEqualTo("SENT");
        assertThat(captor.getAllValues().getLast().getSentAt()).isNotNull();
    }

    @Test
    void missingEmailRemainsPendingSoLaterRetryCanSendAfterProfileIsUpdated() {
        setupDeliveryStore();
        when(userRepository.findByUserId("user-1")).thenReturn(Optional.of(
                User.builder().userId("user-1").email(" ").build()));

        service().deliver(event());

        ArgumentCaptor<SubscriptionEmailDelivery> captor = ArgumentCaptor.forClass(SubscriptionEmailDelivery.class);
        verify(deliveryRepository, times(2)).saveAndFlush(captor.capture());
        assertThat(captor.getAllValues().getLast().getStatus()).isEqualTo("PENDING");
        assertThat(captor.getAllValues().getLast().getLastError()).isEqualTo("EMAIL_MISSING");
        assertThat(captor.getAllValues().getLast().getNextAttemptAt()).isNotNull();
        verifyNoInteractions(emailService);
    }

    @Test
    void smtpFailureLeavesPendingRecordWithBackoffForSchedulerRetry() {
        setupDeliveryStore();
        when(userRepository.findByUserId("user-1")).thenReturn(Optional.of(
                User.builder().userId("user-1").email("student@example.test").build()));
        doThrow(new IllegalStateException("smtp unavailable")).when(emailService)
                .sendHtmlEmailNow(anyString(), anyString(), anyString());

        service().deliver(event());

        ArgumentCaptor<SubscriptionEmailDelivery> captor = ArgumentCaptor.forClass(SubscriptionEmailDelivery.class);
        verify(deliveryRepository, times(2)).saveAndFlush(captor.capture());
        var retry = captor.getAllValues().getLast();
        assertThat(retry.getStatus()).isEqualTo("PENDING");
        assertThat(retry.getAttemptCount()).isEqualTo(1);
        assertThat(retry.getNextAttemptAt()).isNotNull();
    }

    private SubscriptionExpiredEmailDeliveryService service() {
        var service = new SubscriptionExpiredEmailDeliveryService(deliveryRepository, userRepository, emailService);
        ReflectionTestUtils.setField(service, "billingUrl", "https://app.example.test/billing");
        return service;
    }

    private void setupDeliveryStore() {
        Map<String, SubscriptionEmailDelivery> store = new HashMap<>();
        when(deliveryRepository.findById(anyString())).thenAnswer(call -> Optional.ofNullable(store.get(call.getArgument(0))));
        when(deliveryRepository.saveAndFlush(any())).thenAnswer(call -> {
            SubscriptionEmailDelivery delivery = call.getArgument(0);
            if (delivery.getVersion() == null) delivery.setVersion(0L);
            store.put(delivery.getEventId(), delivery);
            return delivery;
        });
        when(deliveryRepository.claimForDelivery(anyString(), any(), any())).thenAnswer(call -> {
            SubscriptionEmailDelivery delivery = store.get(call.getArgument(0));
            var now = (java.time.Instant) call.getArgument(1);
            var staleBefore = (java.time.Instant) call.getArgument(2);
            boolean due = delivery != null && (("PENDING".equals(delivery.getStatus())
                    && delivery.getNextAttemptAt() != null && !delivery.getNextAttemptAt().isAfter(now))
                    || ("SENDING".equals(delivery.getStatus()) && delivery.getClaimedAt() != null
                    && !delivery.getClaimedAt().isAfter(staleBefore)));
            if (!due) return 0;
            delivery.setStatus("SENDING");
            delivery.setClaimedAt(now);
            delivery.setAttemptCount(delivery.getAttemptCount() + 1);
            delivery.setVersion(delivery.getVersion() + 1);
            return 1;
        });
    }

    private SubscriptionExpiredEvent event() {
        return new SubscriptionExpiredEvent("expired-event-1", "user-1", "subscription-1",
                "2026-11-04T12:00:00Z", "2026-11-04T12:00:01Z", "PRO");
    }
}
