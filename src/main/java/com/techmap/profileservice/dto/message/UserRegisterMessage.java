package com.techmap.profileservice.dto.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserRegisterMessage {
    private String uid;
    private String firstName;
    private String lastName;
    private String avatar;
    private String email;
    private String gender;
}
