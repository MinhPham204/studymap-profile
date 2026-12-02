package com.techmap.profileservice.repository.identity;

import com.techmap.profileservice.config.FeignConfig;
import com.techmap.profileservice.dto.identity.request.*;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.identity.response.TokenClientExchangeResponse;
import com.techmap.profileservice.dto.identity.response.TokenUserExchangeResponse;
import com.techmap.profileservice.dto.identity.response.UserResponse;
import feign.QueryMap;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@FeignClient(
        name = "identity-client",
        url = "${idp.url}",
        configuration = FeignConfig.class  // ⚠️ thêm dòng này
)
public interface IdentityClient {
    @PostMapping(
            value = "/realms/"+"${idp.realm}"+"/protocol/openid-connect/token",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    TokenClientExchangeResponse exchangeClientToken(@QueryMap TokenClientExchangeParamRequest param);
    @PostMapping(
            value = "/realms/"+"${idp.realm}"+"/protocol/openid-connect/token",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    TokenUserExchangeResponse exchangeUserToken(@QueryMap TokenUserExchangeParamRequest param);
    @PostMapping(
            value = "/realms/"+"${idp.realm}"+"/protocol/openid-connect/token",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    TokenUserExchangeResponse exchangeNewUserToken(@QueryMap NewUserAccessTokenRequest param);

    @PostMapping(
            value = "/realms/"+"${idp.realm}"+"/protocol/openid-connect/logout",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<?> invalidateToken(@QueryMap LogoutRefreshTokenRequest param);

    @PostMapping(value = "/admin/realms/"+"${idp.realm}"+"/users",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> createUser(@RequestHeader("Authorization") String token,
                                 @RequestBody UserCreationParam param);

    @DeleteMapping(value = "/admin/realms/"+"${idp.realm}"+"/users/{userId}")
    ResponseEntity<Void> deleteUser(@RequestHeader("Authorization") String token,
                                    @PathVariable String userId);

    @PutMapping(value = "/admin/realms/" +"${idp.realm}" +"/users/{userId}")
    ResponseEntity<?> updateUser(@RequestHeader("authorization") String token,
                                 @PathVariable String userId,
                                 @RequestBody UserCreationParam param);

    @PostMapping(value = "/admin/realms/" +"${idp.realm}" + "/users/{userId}/role-mappings/realm")
    ResponseEntity<?> assignRoleForUser(@RequestHeader("authorization") String token,
                                        @PathVariable String userId,
                                        @RequestBody List<AssignRoleParam> params);

    @GetMapping(value = "/admin/realms/" +"${idp.realm}" + "/roles/{roleName}")
    ResponseEntity<RoleResponse> getRoleByName(@RequestHeader("authorization") String token,
                                               @PathVariable String roleName);
    @PutMapping("/admin/realms/" +"${idp.realm}" + "/users/{id}/reset-password")
    ResponseEntity<Void> resetPassword(
            @RequestHeader("Authorization") String token,
            @PathVariable("id") String userId,
            @RequestBody Credential credential
    );
    @GetMapping(value = "/admin/realms/" +"${idp.realm}" + "/users")
    ResponseEntity<List<UserResponse>> getUserByEmail(@RequestHeader("Authorization") String token,
                                                @RequestParam("email") String email);
    @PutMapping("/admin/realms/" +"${idp.realm}" + "/users/{id}/execute-actions-email")
    ResponseEntity<Void> resetPasswordByEmail(
            @RequestHeader("Authorization") String token,
            @PathVariable("id") String userId,
            @RequestBody String[] actions
    );
}
