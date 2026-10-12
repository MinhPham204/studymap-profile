package com.techmap.profileservice.dto.response;

import jakarta.persistence.Access;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserEmailResponse {
    String email;
    String userId;
    String name;
    String avatar;
}
