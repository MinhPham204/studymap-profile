package com.techmap.profileservice.dto.identity.request;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class NewUserAccessTokenRequest {
    String refresh_token;
    String grant_type;
    String client_secret;
    String client_id;
}
