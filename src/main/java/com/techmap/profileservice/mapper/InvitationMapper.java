package com.techmap.profileservice.mapper;

import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.entity.Invitation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.context.annotation.Profile;

@Mapper(componentModel = "spring")
@Profile("invitation")
public interface InvitationMapper {
  @Mapping(target = "emailDeliveryStatus", expression = "java(invitation.getEmailDeliveryStatus() == null ? com.techmap.profileservice.enums.EInvitationEmailStatus.UNKNOWN : invitation.getEmailDeliveryStatus())")
  InvitationResponse toInvitationResponse(Invitation invitation);
}
