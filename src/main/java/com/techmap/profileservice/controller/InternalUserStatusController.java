package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.service.user.AdminUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class InternalUserStatusController {
    private final AdminUserService adminUserService;

    @Value("${security.internal-api-key:}")
    private String internalApiKey;

    @GetMapping("/{userId}/status")
    public ApiResponse<String> status(@PathVariable String userId,
                                           @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey) {
        if (internalApiKey.isBlank() || apiKey == null || !MessageDigest.isEqual(
                internalApiKey.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new AppException(ErrorCode.ACCESS_DENIED);
        }
        return ApiResponse.<String>builder().result(adminUserService.status(userId)).build();
    }
}
