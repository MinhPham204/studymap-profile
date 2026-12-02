package com.techmap.profileservice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BulkInvitationDeliveryStatusRequest {
  @NotEmpty
  @Size(max = 2000)
  private List<@NotBlank @Size(max = 36) String> invitationIds;
}
