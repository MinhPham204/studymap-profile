package com.techmap.profileservice.controller;

import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.service.invitation.IInvitationService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

class InvitationControllerAuditTest {
    @Test
    void recordsSafeRejectedAuditForFailedAdminMutation() {
        IInvitationService invitations = mock(IInvitationService.class);
        AdminAuditEventProjector projector = mock(AdminAuditEventProjector.class);
        InvitationController controller = new InvitationController(invitations, projector);
        var actor = new UsernamePasswordAuthenticationToken("admin-1", "");
        doThrow(new AppException(ErrorCode.INVITATION_PENDING))
                .when(invitations).createInvitation(any(CreateInvitationRequest.class), org.mockito.ArgumentMatchers.eq("admin-1"));

        assertThatThrownBy(() -> controller.createInvitation(new CreateInvitationRequest(), actor))
                .isInstanceOf(AppException.class);

        ArgumentCaptor<Map<String, Object>> event = ArgumentCaptor.forClass(Map.class);
        verify(projector).project(event.capture());
        assertThat(event.getValue()).containsEntry("source", "PROFILE")
                .containsEntry("actorId", "admin-1")
                .containsEntry("action", "INVITATION_CREATE")
                .containsEntry("outcome", "REJECTED")
                .containsEntry("errorCode", "INVITATION_PENDING");
        assertThat(event.getValue().toString()).doesNotContain("token", "email", "rawPayload");
    }
}
