package com.techmap.profileservice.service.identity;

import com.techmap.profileservice.config.IdpProperties;
import com.techmap.profileservice.dto.identity.request.AssignRoleParam;
import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.request.TokenUserExchangeParamRequest;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.identity.response.TokenClientExchangeResponse;
import com.techmap.profileservice.dto.identity.response.TokenUserExchangeResponse;
import com.techmap.profileservice.dto.request.LoginRequestDto;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.repository.identity.IdentityClient;
import feign.FeignException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TokenExchangeService {
    IdentityClient identityClient;
    IdpProperties idpProperties;
    ErrorNormalizer errorNormalizer;

    /**
     * Obtain a client-credentials access token for calling Keycloak Admin API
     * (user creation, role assignment, password reset, etc.).
     * Result is cached; the ErrorNormalizer evicts the cache on 401.
     */
    @Cacheable(value = "client_token", key = "'CLIENT_TOKEN'")
    public String getAccessTokenForClient(TokenClientExchangeParamRequest param) {
        TokenClientExchangeResponse res = identityClient.exchangeClientToken(param);
        log.info("Obtained client token successfully");
        return res.getAccessToken();
    }

    /**
     * Validate user credentials against Keycloak (used to verify old password
     * before a password-change operation).
     */
    public TokenUserExchangeResponse getTokenForUser(LoginRequestDto loginInfo) {
        try {
            TokenUserExchangeParamRequest param = TokenUserExchangeParamRequest.builder()
                    .client_secret(idpProperties.getClientSecret())
                    .grant_type(idpProperties.getGrantTypeUser())
                    .scope(idpProperties.getScope())
                    .client_id(idpProperties.getClientId())
                    .username(loginInfo.getUsername())
                    .password(loginInfo.getPassword())
                    .build();
            return identityClient.exchangeUserToken(param);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    public ResponseEntity<?> createUser(UserCreationParam param) {
        try {
            return identityClient.createUser(getBearerClientToken(), param);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    public ResponseEntity<Void> deleteUser(String userId) {
        try {
            return identityClient.deleteUser(getBearerClientToken(), userId);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    public ResponseEntity<?> createUserDisabled(UserCreationParam param) {
        param.setEnabled(false);
        return createUser(param);
    }

    public ResponseEntity<?> updateUser(String userId, UserCreationParam param) {
        try {
            return identityClient.updateUser(getBearerClientToken(), userId, param);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    public ResponseEntity<?> enableUser(String userId) {
        return updateUser(userId, UserCreationParam.builder().enabled(true).build());
    }

    public ResponseEntity<RoleResponse> getRoleByName(String roleName) {
        try {
            return identityClient.getRoleByName(getBearerClientToken(), roleName);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    public ResponseEntity<?> assignRoleForUser(String userId, List<AssignRoleParam> roles) {
        try {
            return identityClient.assignRoleForUser(getBearerClientToken(), userId, roles);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    private String getBearerClientToken() {
        String accessToken = getAccessTokenForClient(TokenClientExchangeParamRequest.builder()
                .grant_type(idpProperties.getGrantTypeClient())
                .client_id(idpProperties.getClientId())
                .client_secret(idpProperties.getClientSecret())
                .build());
        return "Bearer " + accessToken;
    }
}
