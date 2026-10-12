package com.techmap.profileservice.dto.identity.request;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class LogoutRefreshTokenRequest {
    String client_id;
    String client_secret;
    String refresh_token;
}
