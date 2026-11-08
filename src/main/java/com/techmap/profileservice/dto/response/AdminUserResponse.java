package com.techmap.profileservice.dto.response;

import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Data;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

@Data
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AdminUserResponse {
    String userId;
    String username;
    String email;
    String firstName;
    String lastName;
    String avatar;
    ERole role;
    EUserStatus status;
    LocalDateTime joinAt;
}
