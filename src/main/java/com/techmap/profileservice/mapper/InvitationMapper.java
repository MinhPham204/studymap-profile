package com.techmap.profileservice.mapper;

import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.entity.Invitation;
import org.mapstruct.Mapper;
import org.springframework.context.annotation.Profile;

@Mapper(componentModel = "spring")
@Profile("invitation")
public interface InvitationMapper {
  InvitationResponse toInvitationResponse(Invitation invitation);
}