package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import com.techmap.profileservice.enums.ERole;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvitationCreationCompensationTest {
  @Test
  void deletesOnlyTheNewIdentityWhenLocalPersistenceFails() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    UserRepository users = mock(UserRepository.class);
    IdentityClient identity = mock(IdentityClient.class);
    TokenExchangeService tokens = mock(TokenExchangeService.class);
    EntityManager entityManager = mock(EntityManager.class);
    Query lock = mock(Query.class);
    when(entityManager.createNativeQuery(anyString())).thenReturn(lock);
    when(lock.setParameter(eq("normalizedEmail"), any())).thenReturn(lock);
    when(lock.getSingleResult()).thenReturn(null);
    when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
    when(invitations.findFirstByEmailIgnoreCaseAndStatus(eq("new@example.com"), any())).thenReturn(Optional.empty());
    when(tokens.getAccessTokenForClient(any())).thenReturn("client-token");
    when(identity.getRoleByName("Bearer client-token", "STUDENT"))
        .thenReturn(ResponseEntity.ok(RoleResponse.builder().id("student-role").name("STUDENT").build()));
    when(tokens.createUser(any())).thenReturn(ResponseEntity.created(URI.create("https://identity.test/users/new-id")).build());
    when(invitations.saveAndFlush(any())).thenThrow(new IllegalStateException("local persistence failed"));
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), identity, tokens,
        entityManager, mock(ErrorNormalizer.class), users, mock(InvitationEmailDeliveryService.class),
        mock(UserMapper.class), mock(AdminAuditEventProjector.class));
    CreateInvitationRequest request = new CreateInvitationRequest();
    request.setEmail(" New@Example.com ");
    request.setRole(ERole.STUDENT);

    assertThatThrownBy(() -> service.createInvitation(request, "admin-1"))
        .isInstanceOf(IllegalStateException.class).hasMessage("local persistence failed");

    verify(tokens).deleteUser("new-id");
  }

  @Test
  void duplicateExistingAccountDoesNotProvisionOrDeleteIdentity() {
    UserRepository users = mock(UserRepository.class);
    when(users.findByEmailIgnoreCase("student@example.com"))
        .thenReturn(Optional.of(com.techmap.profileservice.entity.User.builder().email("student@example.com").build()));
    IdentityClient identity = mock(IdentityClient.class);
    EntityManager entityManager = mock(EntityManager.class);
    Query lock = mock(Query.class);
    when(entityManager.createNativeQuery(anyString())).thenReturn(lock);
    when(lock.setParameter(eq("normalizedEmail"), any())).thenReturn(lock);
    when(lock.getSingleResult()).thenReturn(null);
    InvitationService service = new InvitationService(mock(InvitationRepository.class), mock(InvitationMapper.class),
        identity, mock(TokenExchangeService.class), entityManager, mock(ErrorNormalizer.class), users,
        mock(InvitationEmailDeliveryService.class), mock(UserMapper.class), mock(AdminAuditEventProjector.class));
    CreateInvitationRequest request = new CreateInvitationRequest();
    request.setEmail(" Student@Example.com ");
    request.setRole(ERole.STUDENT);

    assertThatThrownBy(() -> service.createInvitation(request, "admin-1"))
        .isInstanceOf(com.techmap.profileservice.exception.AppException.class);
    org.mockito.Mockito.verifyNoInteractions(identity);
  }

  @Test
  void deletesTheNewIdentityWhenRoleAssignmentFails() {
    InvitationRepository invitations = mock(InvitationRepository.class);
    UserRepository users = mock(UserRepository.class);
    IdentityClient identity = mock(IdentityClient.class);
    TokenExchangeService tokens = mock(TokenExchangeService.class);
    EntityManager entityManager = mock(EntityManager.class);
    Query lock = mock(Query.class);
    when(entityManager.createNativeQuery(anyString())).thenReturn(lock);
    when(lock.setParameter(eq("normalizedEmail"), any())).thenReturn(lock);
    when(lock.getSingleResult()).thenReturn(null);
    when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
    when(invitations.findFirstByEmailIgnoreCaseAndStatus(eq("new@example.com"), any())).thenReturn(Optional.empty());
    when(tokens.getAccessTokenForClient(any())).thenReturn("client-token");
    when(identity.getRoleByName("Bearer client-token", "STUDENT"))
        .thenReturn(ResponseEntity.ok(RoleResponse.builder().id("student-role").name("STUDENT").build()));
    when(tokens.createUser(any())).thenReturn(ResponseEntity.created(URI.create("https://identity.test/users/new-id")).build());
    when(identity.assignRoleForUser(eq("Bearer client-token"), eq("new-id"), any()))
        .thenThrow(new IllegalStateException("role assignment failed"));
    InvitationService service = new InvitationService(invitations, mock(InvitationMapper.class), identity, tokens,
        entityManager, mock(ErrorNormalizer.class), users, mock(InvitationEmailDeliveryService.class),
        mock(UserMapper.class), mock(AdminAuditEventProjector.class));
    CreateInvitationRequest request = new CreateInvitationRequest();
    request.setEmail("new@example.com");
    request.setRole(ERole.STUDENT);

    assertThatThrownBy(() -> service.createInvitation(request, "admin-1"))
        .isInstanceOf(IllegalStateException.class).hasMessage("role assignment failed");

    verify(identity).deleteUser("Bearer client-token", "new-id");
  }
}
