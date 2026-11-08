package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.repository.InvitationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvitationServicePaginationTest {
  @Mock InvitationRepository invitationRepository;
  @Mock InvitationMapper invitationMapper;
  @InjectMocks InvitationService invitationService;

  @Test
  void returnsFilteredPageAndTotalFromRepository() {
    Invitation invitation = Invitation.builder().email("person@example.com").status(EInvitationStatus.PENDING).build();
    InvitationResponse response = InvitationResponse.builder().email("person@example.com").status(EInvitationStatus.PENDING).build();
    PageRequest pageRequest = PageRequest.of(2, 10);
    when(invitationRepository.findAllWithFilters(EInvitationStatus.PENDING, "person@example.com", pageRequest))
        .thenReturn(new PageImpl<>(List.of(invitation), pageRequest, 37));
    when(invitationMapper.toInvitationResponse(invitation)).thenReturn(response);

    var result = invitationService.listInvitations(EInvitationStatus.PENDING, "person@example.com", 2, 10);

    verify(invitationRepository).findAllWithFilters(EInvitationStatus.PENDING, "person@example.com", pageRequest);
    assertEquals(2, result.getCurrentPage());
    assertEquals(4, result.getTotalPages());
    assertEquals(10, result.getPageSize());
    assertEquals(37, result.getTotalElements());
    assertEquals(List.of(response), result.getData());
  }
}
