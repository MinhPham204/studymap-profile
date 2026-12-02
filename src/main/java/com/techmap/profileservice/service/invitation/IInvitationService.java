package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.request.AcceptInvitationOAuthRequest;
import com.techmap.profileservice.dto.request.AcceptInvitationRequest;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.dto.request.BulkInvitationValidationRequest;
import com.techmap.profileservice.dto.response.BulkInvitationValidationResponse;
import com.techmap.profileservice.dto.request.BulkInvitationDeliveryStatusRequest;
import com.techmap.profileservice.dto.response.BulkInvitationDeliveryStatusResponse;
import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.ValidateTokenResponse;
import com.techmap.profileservice.enums.EInvitationStatus;

public interface IInvitationService {
  InvitationResponse createInvitation(CreateInvitationRequest request, String createdBy);

  BulkInvitationValidationResponse validateBulkInvitations(BulkInvitationValidationRequest request);

  BulkInvitationDeliveryStatusResponse getBulkDeliveryStatus(BulkInvitationDeliveryStatusRequest request);

  ValidateTokenResponse validateToken(String token);

  void acceptInvitation(AcceptInvitationRequest request);

  void acceptInvitationOAuth(AcceptInvitationOAuthRequest request, String authenticatedUserId);

  void revokeInvitation(String invitationId, String revokedBy);

  InvitationResponse resendInvitation(String invitationId, String resendBy);

  InvitationResponse retryInvitationEmail(String invitationId, String retryBy);

  PageResponse<InvitationResponse> listInvitations(EInvitationStatus status, String email, int page, int size);
}
