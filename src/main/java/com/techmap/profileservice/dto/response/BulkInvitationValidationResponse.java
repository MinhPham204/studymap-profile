package com.techmap.profileservice.dto.response;

import java.util.List;

public record BulkInvitationValidationResponse(List<Row> rows) {
  public record Row(int rowNumber, String email, String role, String outcome, String errorCode, String message) {}
}
