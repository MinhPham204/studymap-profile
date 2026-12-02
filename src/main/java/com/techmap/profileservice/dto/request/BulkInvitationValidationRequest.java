package com.techmap.profileservice.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BulkInvitationValidationRequest {
  @NotEmpty
  @Size(max = 2000)
  @Valid
  private List<@NotNull Row> rows;

  @Data
  public static class Row {
    private int rowNumber;
    @Size(max = 254)
    private String email;
    @Size(max = 10)
    private String role;
  }
}
