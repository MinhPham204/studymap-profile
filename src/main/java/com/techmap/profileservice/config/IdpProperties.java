package com.techmap.profileservice.config;

import lombok.AccessLevel;
import lombok.Data;
import lombok.experimental.FieldDefaults;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
@Data
@FieldDefaults(level = AccessLevel.PRIVATE)
public class IdpProperties {
    @Value("${idp.exchange-token.user.grant-type}")
    String grantTypeUser;
    @Value("${idp.exchange-token.user.refresh-token}")
    String grantTypeRefreshToken;
    @Value("${idp.exchange-token.scope}")
    String scope;
    @Value("${idp.exchange-token.client.grant-type}")
    String grantTypeClient;
    @Value("${idp.client-id}")
    String clientId;
    @Value("${idp.client-secret}")
    String clientSecret;
    @Value("${idp.url}")
    String authServerUrl;
    @Value("${idp.realm}")
    String realm;
}
