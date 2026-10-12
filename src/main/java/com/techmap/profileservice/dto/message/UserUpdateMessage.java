package com.techmap.profileservice.dto.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for propagating user profile updates.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateMessage {
    private String uid;
    private String firstName;
    private String lastName;
    private String avatar;
    private String email;
    private String gender;
}
