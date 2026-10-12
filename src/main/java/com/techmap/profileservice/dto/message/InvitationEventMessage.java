package com.techmap.profileservice.dto.message;

import com.techmap.profileservice.enums.ERole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvitationEventMessage {
  private String email;
  private ERole role;
  private String token;
  private LocalDateTime expiresAt;
  private String originService;
  private String templateKey;
}