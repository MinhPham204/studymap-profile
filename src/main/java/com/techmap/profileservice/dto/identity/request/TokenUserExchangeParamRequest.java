package com.techmap.profileservice.dto.identity.request;

import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Value;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TokenUserExchangeParamRequest {
    String grant_type;
    String client_id;
    String client_secret;
    String username;
    String password;
    String scope;
}
