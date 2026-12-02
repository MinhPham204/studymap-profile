package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.request.AcceptInvitationOAuthRequest;
import com.techmap.profileservice.dto.request.AcceptInvitationRequest;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationValidationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationDeliveryStatusRequest;
import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.ValidateTokenResponse;
import com.techmap.profileservice.dto.response.BulkInvitationValidationResponse;
import com.techmap.profileservice.dto.response.BulkInvitationDeliveryStatusResponse;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.service.invitation.IInvitationService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import com.techmap.profileservice.exception.AppException;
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
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/invitations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InvitationController {
  IInvitationService invitationService;
  AdminAuditEventProjector auditProjector;

  @PostMapping
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<InvitationResponse> createInvitation(
      @Valid @RequestBody CreateInvitationRequest request,
      Authentication authentication) {
    try {
      return ApiResponse.<InvitationResponse>builder()
          .result(invitationService.createInvitation(request, authentication.getName()))
          .message("Invitation created")
          .build();
    } catch (RuntimeException failure) {
      recordInvitationFailure(authentication.getName(), "new-invitation", "INVITATION_CREATE", failure);
      throw failure;
    }
  }

  @PostMapping("/bulk/validate")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<BulkInvitationValidationResponse> validateBulkInvitations(
      @Valid @RequestBody BulkInvitationValidationRequest request) {
    return ApiResponse.<BulkInvitationValidationResponse>builder()
        .result(invitationService.validateBulkInvitations(request))
        .build();
  }

  @PostMapping("/bulk/delivery-status")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<BulkInvitationDeliveryStatusResponse> getBulkDeliveryStatus(
      @Valid @RequestBody BulkInvitationDeliveryStatusRequest request) {
    return ApiResponse.<BulkInvitationDeliveryStatusResponse>builder()
        .result(invitationService.getBulkDeliveryStatus(request))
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
    try {
      invitationService.revokeInvitation(invitationId, authentication.getName());
    } catch (RuntimeException failure) {
      recordInvitationFailure(authentication.getName(), invitationId, "INVITATION_REVOKE", failure);
      throw failure;
    }
    return ApiResponse.<Void>builder()
        .message("Invitation revoked")
        .build();
  }

  @PostMapping("/{id}/resend")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<InvitationResponse> resendInvitation(@PathVariable("id") String invitationId, Authentication authentication) {
    try {
      return ApiResponse.<InvitationResponse>builder()
            .result(invitationService.resendInvitation(invitationId, authentication.getName()))
            .message("Invitation resent")
            .build();
    } catch (RuntimeException failure) {
      recordInvitationFailure(authentication.getName(), invitationId, "INVITATION_RESEND", failure);
      throw failure;
    }
  }

  @PostMapping("/{id}/retry-email")
  @PreAuthorize("hasAnyAuthority('ADMIN')")
  public ApiResponse<InvitationResponse> retryInvitationEmail(
      @PathVariable("id") String invitationId, Authentication authentication) {
    try {
      return ApiResponse.<InvitationResponse>builder()
          .result(invitationService.retryInvitationEmail(invitationId, authentication.getName()))
          .message("Invitation email queued")
          .build();
    } catch (RuntimeException failure) {
      recordInvitationFailure(authentication.getName(), invitationId, "INVITATION_RESEND", failure);
      throw failure;
    }
  }

  private void recordInvitationFailure(String actor, String targetId, String action, RuntimeException failure) {
    String eventId = "profile.invitation.rejected." + UUID.randomUUID();
    Map<String, Object> event = new HashMap<>();
    event.put("eventId", eventId); event.put("correlationId", eventId); event.put("source", "PROFILE");
    event.put("actorId", actor); event.put("targetType", "INVITATION"); event.put("targetId", targetId);
    event.put("action", action); event.put("before", Map.of()); event.put("after", Map.of());
    event.put("outcome", failure instanceof AppException ? "REJECTED" : "FAILURE");
    event.put("errorCode", failure instanceof AppException appException
        ? appException.getErrorCode().name() : "INVITATION_OPERATION_FAILED");
    event.put("occurredAt", Instant.now().toString());
    auditProjector.project(event);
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
