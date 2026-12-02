package com.techmap.profileservice.dto.response;

import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EInvitationEmailStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvitationResponse {
  private String id;
  private String email;
  private ERole role;
  private EInvitationStatus status;
  private LocalDateTime expiresAt;
  private LocalDateTime createdAt;
  private EInvitationEmailStatus emailDeliveryStatus;
  private String emailDeliveryErrorCode;
}
