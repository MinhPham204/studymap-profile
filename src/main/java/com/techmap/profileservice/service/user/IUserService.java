package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.request.UpdateProfileRequest;
import com.techmap.profileservice.dto.request.UserRequest;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.UserEmailResponse;
import com.techmap.profileservice.dto.response.UserResponse;
import com.techmap.profileservice.enums.ERole;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IUserService {
    void forgotPassword(String email);

    void changePassword(String currentPassword, String newPassword);

    UserResponse register(UserRequest request);

    UserResponse getMyProfile();

    UserResponse updateUser(UpdateProfileRequest request);

    void removeUser(String userId);

    String uploadAvatar(MultipartFile file);

    List<UserEmailResponse> getUserByIds(List<String> userIds);

    PageResponse<UserEmailResponse> findUserByEmailAndUserId(
            int page,
            int size,
            String email,
            String userId,
            ERole role);

    UserResponse findUserById(String userId);
}
