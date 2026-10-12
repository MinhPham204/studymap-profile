package com.techmap.profileservice.config;

import lombok.AccessLevel;
import lombok.Data;
import lombok.experimental.FieldDefaults;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

@Configuration
@Data
@FieldDefaults(level = AccessLevel.PRIVATE)
@ConfigurationProperties(prefix = "app.cookie")
public class CookieProperties {
    long maxAgeAccessToken;
    long maxAgeRefreshToken;
    boolean secure;
    String sameSite;
    boolean httpOnly;
    String path;
    String accessToken;
    String refreshToken;
}
