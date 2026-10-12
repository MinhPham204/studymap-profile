package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.request.AcceptInvitationOAuthRequest;
import com.techmap.profileservice.dto.request.AcceptInvitationRequest;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.ValidateTokenResponse;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.service.invitation.IInvitationService;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/invitations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InvitationController {
  IInvitationService invitationService;

  @PostMapping
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<InvitationResponse> createInvitation(
      @Valid @RequestBody CreateInvitationRequest request,
      Authentication authentication) {
    return ApiResponse.<InvitationResponse>builder()
        .result(invitationService.createInvitation(request, authentication.getName()))
        .message("Invitation created")
        .build();
  }

  @GetMapping
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<PageResponse<InvitationResponse>> listInvitations(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size,
      @RequestParam(required = false) EInvitationStatus status,
      @RequestParam(required = false) String email) {
    return ApiResponse.<PageResponse<InvitationResponse>>builder()
        .result(invitationService.listInvitations(status, email, page, size))
        .build();
  }

  @PatchMapping("/{id}/revoke")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<Void> revokeInvitation(@PathVariable("id") String invitationId, Authentication authentication) {
    invitationService.revokeInvitation(invitationId, authentication.getName());
    return ApiResponse.<Void>builder()
        .message("Invitation revoked")
        .build();
  }

  @PostMapping("/{id}/resend")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<InvitationResponse> resendInvitation(@PathVariable("id") String invitationId, Authentication authentication) {
    return ApiResponse.<InvitationResponse>builder()
            .result(invitationService.resendInvitation(invitationId, authentication.getName()))
            .message("Invitation resent")
            .build();
  }
  @GetMapping("/validate")
  public ApiResponse<ValidateTokenResponse> validateToken(@RequestParam("token") String token) {
    return ApiResponse.<ValidateTokenResponse>builder()
        .result(invitationService.validateToken(token))
        .build();
  }

  @PostMapping("/accept")
  public ApiResponse<Void> acceptInvitation(@Valid @RequestBody AcceptInvitationRequest request) {
    invitationService.acceptInvitation(request);
    return ApiResponse.<Void>builder()
        .message("Invitation accepted")
        .build();
  }

  @PostMapping("/accept-oauth")
  public ApiResponse<Void> acceptInvitationOAuth(
      @Valid @RequestBody AcceptInvitationOAuthRequest request,
      Authentication authentication) {
    invitationService.acceptInvitationOAuth(request, authentication.getName());
    return ApiResponse.<Void>builder()
        .message("Invitation accepted")
        .build();
  }
}