package com.techmap.profileservice.mapper;

import com.techmap.profileservice.dto.identity.request.TokenUserExchangeParamRequest;
import com.techmap.profileservice.dto.identity.response.TokenUserExchangeResponse;
import com.techmap.profileservice.dto.request.LoginRequestDto;
import com.techmap.profileservice.dto.response.LoginResponseDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface AuthenticationMapper {
    TokenUserExchangeParamRequest toLoginRequestDto(LoginRequestDto loginRequestDto);
    LoginResponseDto toLoginResponseDto(TokenUserExchangeResponse tokenUserExchangeResponse);
}
