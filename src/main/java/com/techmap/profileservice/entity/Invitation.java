package com.techmap.profileservice.entity;

import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.enums.ERole;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "invitation", indexes = {
         @Index(name = "idx_email", columnList = "email")
})
public class Invitation {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private String id;

  private String email;

  @Column(nullable = false)
  private ERole role;

  private EInvitationStatus status;

  private String tokenHash;

  private LocalDateTime expiresAt;

  private LocalDateTime acceptedAt;

  private LocalDateTime revokedAt;

  private String revokedBy;

  private String createdBy;

  private String invitedUserId;

  @Enumerated(EnumType.STRING)
  private EInvitationEmailStatus emailDeliveryStatus;

  private String emailDeliveryAttemptId;

  private String emailDeliveryErrorCode;

  private LocalDateTime emailSentAt;

  @CreatedDate
  private LocalDateTime createdAt;

  @LastModifiedDate
  private LocalDateTime updatedAt;
}
