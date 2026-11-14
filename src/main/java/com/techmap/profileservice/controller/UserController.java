package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.request.*;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.UserEmailResponse;
import com.techmap.profileservice.dto.response.UserResponse;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.service.user.UserService;
import com.techmap.profileservice.service.user.AdminUserService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserController {
    UserService userService;
    AdminUserService adminUserService;

    @PostMapping("/register")
    @PreAuthorize("denyAll()")
    ApiResponse<UserResponse> register(@Valid @RequestBody UserRequest request) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.register(request))
                .build();
    }

    @GetMapping("/my-profile")
    @PreAuthorize("hasAnyAuthority('TEACHER', 'STUDENT', 'ADMIN')")
    ApiResponse<UserResponse> getMyProfile() {
        return ApiResponse.<UserResponse>builder()
                .result(userService.getMyProfile())
                .build();
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('TEACHER', 'STUDENT', 'ADMIN')")
    ApiResponse<UserResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.updateUser(request))
                .build();
    }

    @PatchMapping("/remove/{userId}")
    @PreAuthorize("hasAnyAuthority('ADMIN')")
    ApiResponse<?> deactivateUser(@PathVariable String userId, Authentication authentication) {
        return ApiResponse.builder()
                .result(adminUserService.deactivate(authentication.getName(), userId))
                .message("Account deactivated")
                .build();
    }

    @PostMapping("/change-password")
    @PreAuthorize("hasAnyAuthority('TEACHER', 'STUDENT', 'ADMIN')")
    ApiResponse<?> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(request.getCurrentPassword(), request.getNewPassword());
        return ApiResponse.builder().message("Success").build();
    }

    @PostMapping("/forgot-password")
    ApiResponse<?> changePassword(@Valid @RequestBody ForgotPasswordRequest request) {
        userService.forgotPassword(request.getEmail());
        return ApiResponse.builder().message("Success").build();
    }

    @PostMapping(value = "/update-avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResponse<String> updateAvatar(@RequestParam("file") MultipartFile file) {
        return ApiResponse.<String>builder()
                .result(userService.uploadAvatar(file))
                .message("Success")
                .build();
    }

    @GetMapping
    public ApiResponse<PageResponse<UserEmailResponse>> getEmailsOfUser(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "") String email,
            @RequestParam(defaultValue = "") String userId,
            @RequestParam(defaultValue = "TEACHER") ERole role) {
        return ApiResponse.<PageResponse<UserEmailResponse>>builder()
                .result(userService.findUserByEmailAndUserId(page, size, email, userId, role))
                .message("User find by email: " + email).build();
    }

    @PostMapping("/bulk")
    public ApiResponse<List<UserEmailResponse>> getUsersBulk(
            @Valid @RequestBody BulkUserRequest request) {
        return ApiResponse.<List<UserEmailResponse>>builder()
                .result(userService.getUserByIds(request.getUserIds()))
                .message("Get user list successfully")
                .build();
    }

}
