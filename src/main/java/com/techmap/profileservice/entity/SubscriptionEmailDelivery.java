package com.techmap.profileservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "subscription_email_deliveries", indexes = {
        @Index(name = "idx_subscription_email_delivery_retry", columnList = "status,next_attempt_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionEmailDelivery {
    @Id
    @Column(name = "event_id", nullable = false, length = 255)
    private String eventId;

    @Column(name = "user_id", nullable = false, length = 255)
    private String userId;

    @Column(name = "period_end", length = 80)
    private String periodEnd;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error", length = 120)
    private String lastError;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
