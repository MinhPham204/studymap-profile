package com.techmap.profileservice.dto.response;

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
public class ValidateTokenResponse {
  private boolean valid;
  private String email;
  private ERole role;
  private LocalDateTime expiresAt;
}