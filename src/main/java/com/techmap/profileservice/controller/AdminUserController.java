package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.response.AdminUserResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.service.user.AdminUserService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ADMIN')")
@Validated
public class AdminUserController {
    private final AdminUserService adminUserService;

    @GetMapping
    @Operation(summary = "List users for administrators", description = "Returns a server-paginated, filtered user directory. page is zero-based and size is 1..100.")
    public ApiResponse<PageResponse<AdminUserResponse>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) ERole role,
            @RequestParam(required = false) EUserStatus status) {
        return ApiResponse.<PageResponse<AdminUserResponse>>builder()
                .result(adminUserService.list(email, role, status, page, size))
                .build();
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Get account details by Keycloak userId")
    public ApiResponse<AdminUserResponse> get(@PathVariable String userId) {
        return ApiResponse.<AdminUserResponse>builder().result(adminUserService.get(userId)).build();
    }

    @PatchMapping("/{userId}/deactivate")
    @Operation(summary = "Deactivate an account", description = "Disables Keycloak and Profile access, records an audit event, and rejects self-deactivation or deactivation of the last active administrator.")
    public ApiResponse<AdminUserResponse> deactivate(@PathVariable String userId, Authentication authentication) {
        return ApiResponse.<AdminUserResponse>builder()
                .result(adminUserService.deactivate(authentication.getName(), userId))
                .message("Account deactivated")
                .build();
    }

    @GetMapping("/{userId}/audit")
    @Operation(summary = "List account lifecycle audit events")
    public ApiResponse<PageResponse<com.techmap.profileservice.dto.response.AdminAccountAuditResponse>> audit(
            @PathVariable String userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.<PageResponse<com.techmap.profileservice.dto.response.AdminAccountAuditResponse>>builder()
                .result(adminUserService.audit(userId, page, size)).build();
    }
}
