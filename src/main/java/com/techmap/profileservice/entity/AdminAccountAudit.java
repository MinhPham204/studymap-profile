package com.techmap.profileservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "admin_account_audit", indexes = {
        @Index(name = "idx_admin_audit_target_time", columnList = "targetUserId, createdAt")
})
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAccountAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    @Column(nullable = false)
    private String actorUserId;
    @Column(nullable = false)
    private String targetUserId;
    @Column(nullable = false)
    private String action;
    private String previousStatus;
    private String resultingStatus;
    @Column(nullable = false)
    private String outcome;
    private String failureCode;
    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
