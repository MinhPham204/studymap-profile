package com.techmap.profileservice.mapper;

import com.techmap.profileservice.dto.message.UserRegisterMessage;
import com.techmap.profileservice.dto.message.UserUpdateMessage;
import com.techmap.profileservice.dto.request.UserRequest;
import com.techmap.profileservice.dto.response.UserResponse;
import com.techmap.profileservice.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {
    User toUser(UserRequest request);
    @Mapping(source = "id", target = "id")
    UserResponse toUserResponse(User user);
    @Mapping(source = "userId", target = "uid")
    UserUpdateMessage toUserUpdateMessage(User user);
    @Mapping(source = "userId", target = "uid")
    UserRegisterMessage toUserRegisterMessage(User user);
}