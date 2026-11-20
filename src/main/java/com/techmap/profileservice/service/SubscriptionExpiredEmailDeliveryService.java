package com.techmap.profileservice.service;

import com.techmap.profileservice.dto.message.SubscriptionExpiredEvent;
import com.techmap.profileservice.entity.SubscriptionEmailDelivery;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.SubscriptionEmailDeliveryRepository;
import com.techmap.profileservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionExpiredEmailDeliveryService {
    private static final String PENDING = "PENDING";
    private static final String SENDING = "SENDING";
    private static final String SENT = "SENT";
    private final SubscriptionEmailDeliveryRepository deliveryRepository;
    private final UserRepository userRepository;
    private final IEmailService emailService;

    @Value("${payment.billing-url:https://memap.id.vn/billing}")
    private String billingUrl;

    public void deliver(SubscriptionExpiredEvent event) {
        validate(event);
        Instant now = Instant.now();
        SubscriptionEmailDelivery delivery = findOrCreate(event, now);
        if (SENT.equals(delivery.getStatus())) return;
        if (deliveryRepository.claimForDelivery(event.eventId(), now, now.minusSeconds(300)) == 0) return;
        delivery = deliveryRepository.findById(event.eventId()).orElseThrow();

        User user = userRepository.findByUserId(event.userId()).orElse(null);
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            delivery.setStatus(PENDING);
            delivery.setLastError(user == null ? "USER_NOT_FOUND" : "EMAIL_MISSING");
            delivery.setNextAttemptAt(now.plusSeconds(retryDelay(delivery.getAttemptCount())));
            delivery.setClaimedAt(null);
            deliveryRepository.saveAndFlush(delivery);
            return;
        }

        try {
            emailService.sendHtmlEmailNow(user.getEmail(), "Your StudyMap PRO plan has expired",
                    buildHtml(event.periodEnd()));
        } catch (RuntimeException failure) {
            delivery.setStatus(PENDING);
            delivery.setLastError(failure.getClass().getSimpleName());
            delivery.setNextAttemptAt(now.plusSeconds(retryDelay(delivery.getAttemptCount())));
            deliveryRepository.saveAndFlush(delivery);
            log.warn("Subscription expiry email will retry eventId={} attempt={}",
                    event.eventId(), delivery.getAttemptCount());
            return;
        }
        delivery.setStatus(SENT);
        delivery.setSentAt(Instant.now());
        delivery.setNextAttemptAt(null);
        delivery.setLastError(null);
        deliveryRepository.saveAndFlush(delivery);
    }

    @Scheduled(fixedDelayString = "${payment.email-retry-interval-ms:60000}")
    public void retryPending() {
        Instant now = Instant.now();
        var pending = deliveryRepository.findTop100ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(PENDING, now);
        pending.forEach(delivery -> deliver(toEvent(delivery)));
        var staleClaims = deliveryRepository.findTop100ByStatusAndClaimedAtLessThanEqualOrderByClaimedAtAsc(
                SENDING, now.minusSeconds(300));
        staleClaims.forEach(delivery -> deliver(toEvent(delivery)));
    }

    private SubscriptionEmailDelivery findOrCreate(SubscriptionExpiredEvent event, Instant now) {
        return deliveryRepository.findById(event.eventId()).orElseGet(() -> {
            SubscriptionEmailDelivery newDelivery = SubscriptionEmailDelivery.builder()
                    .eventId(event.eventId()).userId(event.userId()).periodEnd(event.periodEnd())
                    .status(PENDING).attemptCount(0).nextAttemptAt(now).build();
            try {
                return deliveryRepository.saveAndFlush(newDelivery);
            } catch (DataIntegrityViolationException duplicate) {
                return deliveryRepository.findById(event.eventId()).orElseThrow(() -> duplicate);
            }
        });
    }

    private SubscriptionExpiredEvent toEvent(SubscriptionEmailDelivery delivery) {
        return new SubscriptionExpiredEvent(delivery.getEventId(), delivery.getUserId(), null,
                delivery.getPeriodEnd(), null, "PRO");
    }

    private long retryDelay(int attempts) {
        return Math.min(3600, 30L << Math.min(attempts - 1, 7));
    }

    private String buildHtml(String periodEnd) {
        String safePeriodEnd = escapeHtml(periodEnd == null ? "" : periodEnd);
        return "<html><body><h1>Your PRO plan has expired</h1>"
                + "<p>Your account is now on the FREE plan. Your existing data remains available.</p>"
                + "<p>Your paid period ended: " + safePeriodEnd + "</p>"
                + "<p><a href=\"" + escapeHtml(billingUrl) + "\">Choose a PRO plan</a></p></body></html>";
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#x27;");
    }

    private void validate(SubscriptionExpiredEvent event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank()
                || event.userId() == null || event.userId().isBlank()) {
            throw new IllegalArgumentException("Subscription expiry event requires eventId and userId");
        }
    }
}
