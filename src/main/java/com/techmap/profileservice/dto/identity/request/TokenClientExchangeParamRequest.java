package com.techmap.profileservice.dto.identity.request;

import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Value;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TokenClientExchangeParamRequest {
    String grant_type;
    String client_id;
    String client_secret;
}
