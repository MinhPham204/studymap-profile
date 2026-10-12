package com.techmap.profileservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

@Service
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@RequiredArgsConstructor
@Slf4j
public class RedisService {

    RedisTemplate<String, String> redisTemplate;
    ObjectMapper objectMapper;

    @Value("${app.cookie.maxAgeAccessToken:3600}")
    @NonFinal
    long timeToLiveAccessToken;

    private static final String BLACKLIST_PREFIX = "BLACKLIST:";

    /**
     * Add token to blacklist using JTI and auto-calculate TTL from token expiry
     * 
     * @param token The JWT token to blacklist
     */
    public void addToBlacklist(String token) {
        try {
            String jti = extractJti(token);
            long ttl = calculateTtl(token);

            if (jti != null && ttl > 0) {
                String key = BLACKLIST_PREFIX + jti;
                redisTemplate.opsForValue().set(key, "revoked", ttl, TimeUnit.SECONDS);
                log.info("🔒 Token added to blacklist, JTI: {}, TTL: {} seconds", jti, ttl);
            } else {
                // Fallback to signature-based key
                String key = BLACKLIST_PREFIX + getSignature(token);
                redisTemplate.opsForValue().set(key, "revoked", timeToLiveAccessToken, TimeUnit.SECONDS);
                log.info("🔒 Token added to blacklist (fallback), TTL: {} seconds", timeToLiveAccessToken);
            }
        } catch (Exception e) {
            log.error("❌ Failed to add token to blacklist: {}", e.getMessage());
            // Fallback
            String key = BLACKLIST_PREFIX + getSignature(token);
            redisTemplate.opsForValue().set(key, "revoked", timeToLiveAccessToken, TimeUnit.SECONDS);
        }
    }

    /**
     * Check if token is blacklisted
     * 
     * @param token The JWT token to check
     * @return true if token is blacklisted (revoked), false otherwise
     */
    public boolean isBlacklisted(String token) {
        try {
            String jti = extractJti(token);

            if (jti != null) {
                String key = BLACKLIST_PREFIX + jti;
                Boolean exists = redisTemplate.hasKey(key);
                if (exists != null && exists) {
                    log.debug("🚫 Token is blacklisted (JTI: {})", jti);
                    return true;
                }
            }

            // Also check signature-based key for backward compatibility
            String signatureKey = BLACKLIST_PREFIX + getSignature(token);
            Boolean existsSignature = redisTemplate.hasKey(signatureKey);
            if (existsSignature != null && existsSignature) {
                log.debug("🚫 Token is blacklisted (signature)");
                return true;
            }

            return false;
        } catch (RedisConnectionFailureException e) {
            // Redis infrastructure failure — fail open to avoid blocking all users
            log.warn("⚠️ Redis connection failed during blacklist check, failing open: {}", e.getMessage());
            return false;
        } catch (Exception e) {
            log.error("❌ Failed to check blacklist, failing closed for security: {}", e.getMessage());
            return true;
        }
    }

    /**
     * Extract JTI (JWT ID) from token
     */
    private String extractJti(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3)
                return null;

            String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
            JsonNode jsonNode = objectMapper.readTree(payload);

            if (jsonNode.has("jti")) {
                return jsonNode.get("jti").asText();
            }
            return null;
        } catch (Exception e) {
            log.debug("Could not extract JTI: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Calculate TTL based on token expiry time
     * Returns remaining seconds until token expires
     */
    private long calculateTtl(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3)
                return timeToLiveAccessToken;

            String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
            JsonNode jsonNode = objectMapper.readTree(payload);

            if (jsonNode.has("exp")) {
                long expiry = jsonNode.get("exp").asLong();
                long now = Instant.now().getEpochSecond();
                long ttl = expiry - now;

                // Return at least 1 second, or default if token already expired
                return ttl > 0 ? ttl : timeToLiveAccessToken;
            }
            return timeToLiveAccessToken;
        } catch (Exception e) {
            log.debug("Could not calculate TTL: {}", e.getMessage());
            return timeToLiveAccessToken;
        }
    }

    /**
     * Get signature part of JWT token (fallback key)
     */
    private String getSignature(String token) {
        String[] parts = token.split("\\.");
        if (parts.length == 3) {
            String signature = parts[2];
            // Use last 32 chars of signature
            return signature.length() > 32
                    ? signature.substring(signature.length() - 32)
                    : signature;
        }
        return String.valueOf(token.hashCode());
    }
}
