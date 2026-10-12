package com.techmap.profileservice.exception;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.techmap.profileservice.dto.identity.request.KeyCloakError;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Component
@Slf4j
public class ErrorNormalizer {
    private final ObjectMapper objectMapper;
    private final Map<String, ErrorCode> errorMap;
    private final CacheManager cacheManager;

    public ErrorNormalizer(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
        objectMapper = new ObjectMapper();
        errorMap = new HashMap<>();
        errorMap.put("User exists with same email", ErrorCode.EMAIL_EXISTED);
        errorMap.put("User exists with same username", ErrorCode.USERNAME_EXISTED);
        errorMap.put("User name is missing", ErrorCode.USERNAME_IS_MISSING);
        errorMap.put("Invalid user credentials", ErrorCode.INVALID_USERNAME_OR_PASSWORD);
        errorMap.put("Account is not fully set up", ErrorCode.ACCOUNT_NOT_FULLY_SETUP);
    }

    public AppException handleKeyCloakException(FeignException exception) {
        try {
            String body = exception.contentUTF8();
            log.info("exception: status={}, message={}, body={}", exception.status(), exception.getMessage(), body);

            if (exception.status() == 401) {
                evictClientTokenCache();
                return new AppException(ErrorCode.UNAUTHENTICATED);
            }

            if (body != null && !body.isBlank()) {
                var response = objectMapper.readValue(body, KeyCloakError.class);
                if (response != null && response.getErrorMessage() != null) {
                    if (Objects.nonNull(errorMap.get(response.getErrorMessage()))) {
                        return new AppException(errorMap.get(response.getErrorMessage()));
                    }
                }
            }
        } catch (JsonProcessingException e) {
            log.error("Failed to parse Keycloak error body: {}", e.getMessage());
        }
        return new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION);
    }

    private void evictClientTokenCache() {
        try {
            var cache = cacheManager.getCache("client_token");
            if (cache != null) {
                cache.evict("CLIENT_TOKEN");
                log.info("Evicted client_token cache due to 401 response from Keycloak");
            }
        } catch (Exception e) {
            log.warn("Failed to evict client_token cache: {}", e.getMessage());
        }
    }
}
