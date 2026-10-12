package com.techmap.profileservice.dto.request;

import com.techmap.profileservice.enums.EGender;
import com.techmap.profileservice.enums.ERole;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserRequest {
    @NotBlank(message = "First name is required")
    private String firstName;

    @NotBlank(message = "Last name is required")
    private String lastName;

    @Email(message = "Email is invalid")
    @NotBlank(message = "Email is required")
    private String email;

    @Size(min = 5, max = 50, message = "Username must be between 5 and 50 characters")
    @NotBlank(message = "Username is required")
    private String username;

    @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$#!%*?&]).{8,}$",
            message = "Password must be at least 8 characters long, include an uppercase, a lowercase, a number, and a special character"
    )
    @NotBlank(message = "Password is required")
    private String password;

    @NotNull(message = "Gender is required")
    private EGender gender;

    @NotNull(message = "Role is required")
    private ERole role;
}
