package com.techmap.profileservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "admin_audit_events", indexes = {
        @Index(name = "idx_admin_audit_event_time", columnList = "occurred_at,id"),
        @Index(name = "idx_admin_audit_event_target_time", columnList = "target_type,target_id,occurred_at"),
        @Index(name = "idx_admin_audit_event_actor_time", columnList = "actor_id,occurred_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAuditEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "event_id", nullable = false, unique = true, length = 255)
    private String eventId;

    @Column(nullable = false, length = 30)
    private String source;

    @Column(name = "actor_id", nullable = false, length = 255)
    private String actorId;

    @Column(name = "target_type", nullable = false, length = 60)
    private String targetType;

    @Column(name = "target_id", nullable = false, length = 255)
    private String targetId;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "before_json", columnDefinition = "text")
    private String beforeJson;

    @Column(name = "after_json", columnDefinition = "text")
    private String afterJson;

    @Column(nullable = false, length = 20)
    private String outcome;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(name = "correlation_id", length = 255)
    private String correlationId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "projected_at", nullable = false)
    private Instant projectedAt;
}
