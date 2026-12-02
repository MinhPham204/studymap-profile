package com.techmap.profileservice.dto.response;

import com.techmap.profileservice.enums.EInvitationEmailStatus;
import com.techmap.profileservice.enums.EInvitationStatus;

import java.time.LocalDateTime;
import java.util.List;

public record BulkInvitationDeliveryStatusResponse(List<Row> rows) {
  public record Row(String invitationId, EInvitationStatus status, EInvitationEmailStatus emailDeliveryStatus,
                    String emailDeliveryErrorCode, LocalDateTime expiresAt) {}
}
