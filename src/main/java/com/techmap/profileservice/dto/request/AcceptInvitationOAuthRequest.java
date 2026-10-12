package com.techmap.profileservice.dto.request;

import com.techmap.profileservice.enums.EGender;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcceptInvitationOAuthRequest {
    @NotBlank(message = "Token is required")
    private String token;

    private String firstName;

    private String lastName;

    private EGender gender;
}