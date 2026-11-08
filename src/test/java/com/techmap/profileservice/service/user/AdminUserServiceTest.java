package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.controller.AdminUserController;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.AdminAccountAuditRepository;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import jakarta.persistence.EntityManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import jakarta.persistence.Query;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.entity.AdminAccountAudit;
import org.springframework.http.ResponseEntity;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminUserServiceTest {
    private final UserRepository repository = mock(UserRepository.class);
    private final AdminAccountAuditRepository auditRepository = mock(AdminAccountAuditRepository.class);
    private final TokenExchangeService tokenExchangeService = mock(TokenExchangeService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final AdminAccountAuditWriter auditWriter = mock(AdminAccountAuditWriter.class);
    private final AdminAuditEventProjector auditEventProjector = mock(AdminAuditEventProjector.class);
    private final AdminUserService service = new AdminUserService(repository,
            auditRepository, tokenExchangeService, entityManager, redisTemplate, auditWriter, auditEventProjector);

    private void mockAdvisoryLock() {
        Query lock = mock(Query.class);
        when(entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(719304821)")).thenReturn(lock);
        when(lock.getSingleResult()).thenReturn(null);
    }

    @Test
    void listReturnsPageMetadataAndRealUserFields() {
        User user = User.builder().userId("kc-user-1").username("student-one")
                .email("one@example.test").firstName("First").lastName("Last")
                .role(ERole.STUDENT).status(EUserStatus.REMOVED)
                .joinAt(LocalDateTime.parse("2026-10-01T10:00:00")).build();
        when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(1, 1), 2));

        PageResponse<?> result = service.list("example", ERole.STUDENT, EUserStatus.REMOVED, 1, 1);

        assertEquals(1, result.getCurrentPage());
        assertEquals(2, result.getTotalPages());
        assertEquals(1, result.getPageSize());
        assertEquals(2, result.getTotalElements());
        var row = (com.techmap.profileservice.dto.response.AdminUserResponse) result.getData().getFirst();
        assertEquals("kc-user-1", row.getUserId());
        assertEquals(ERole.STUDENT, row.getRole());
        assertEquals(EUserStatus.REMOVED, row.getStatus());
        assertEquals(LocalDateTime.parse("2026-10-01T10:00:00"), row.getJoinAt());
        verify(repository).findAll(any(org.springframework.data.jpa.domain.Specification.class),
                eq(PageRequest.of(1, 1, Sort.by(Sort.Order.desc("joinAt"), Sort.Order.asc("userId")))));
    }

    @Test
    void listRejectsInvalidPagination() {
        assertThrows(AppException.class, () -> service.list(null, null, null, -1, 10));
        assertThrows(AppException.class, () -> service.list(null, null, null, 0, 101));
        verifyNoInteractions(repository);
    }

    @Test
    void getLooksUpByKeycloakUserId() {
        User user = User.builder().userId("kc-user-2").email("two@example.test")
                .role(ERole.TEACHER).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("kc-user-2")).thenReturn(Optional.of(user));
        var detail = service.get("kc-user-2");
        assertEquals("kc-user-2", detail.getUserId());
        assertEquals("two@example.test", detail.getEmail());
        assertEquals(ERole.TEACHER, detail.getRole());
        assertEquals(EUserStatus.ACTIVE, detail.getStatus());
        verify(repository).findByUserId("kc-user-2");
    }

    @Test
    void getReturnsNotFoundForUnknownKeycloakUserId() {
        when(repository.findByUserId("missing")).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.get("missing"));
    }

    @Test
    void responseDtoContainsNoCredentialFieldsAndStatusLookupUsesKeycloakId() {
        assertTrue(java.util.Arrays.stream(com.techmap.profileservice.dto.response.AdminUserResponse.class.getDeclaredFields())
                .noneMatch(field -> field.getName().toLowerCase().matches(".*(password|token|secret|credential).*")));
        when(repository.findByUserId("kc-status")).thenReturn(Optional.of(
                User.builder().userId("kc-status").status(EUserStatus.BANED).build()));

        assertEquals("BANED", service.status("kc-status"));
    }

    @Test
    void adminEndpointsRequireAdminAuthority() {
        assertEquals("hasAuthority('ADMIN')",
                AdminUserController.class.getAnnotation(PreAuthorize.class).value());
    }

    @Test
    void deactivateRejectsSelfAndDoesNotCallIdentityProvider() {
        mockAdvisoryLock();
        User admin = User.builder().userId("admin-1").role(ERole.ADMIN).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("admin-1")).thenReturn(Optional.of(admin));

        assertThrows(AppException.class, () -> service.deactivate("admin-1", "admin-1"));

        verifyNoInteractions(tokenExchangeService, auditRepository);
        verify(auditWriter).recordRejected("admin-1", "admin-1", "ACTIVE", "SELF_DEACTIVATION_BLOCKED");
    }

    @Test
    void deactivateUnknownUserReturnsNotFoundAndRepeatDoesNotCreateNewSuccessAudit() {
        mockAdvisoryLock();
        when(repository.findByUserId("missing-user")).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.deactivate("admin-1", "missing-user"));

        User removed = User.builder().userId("already-removed").role(ERole.STUDENT)
                .status(EUserStatus.REMOVED).build();
        when(repository.findByUserId("already-removed")).thenReturn(Optional.of(removed));
        assertEquals(EUserStatus.REMOVED, service.deactivate("admin-1", "already-removed").getStatus());

        verifyNoInteractions(tokenExchangeService, auditRepository);
    }

    @Test
    void deactivateRejectsLastActiveAdmin() {
        mockAdvisoryLock();
        User admin = User.builder().userId("admin-2").role(ERole.ADMIN).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("admin-2")).thenReturn(Optional.of(admin));
        when(repository.countByRoleAndStatus(ERole.ADMIN, EUserStatus.ACTIVE)).thenReturn(1L);

        assertThrows(AppException.class, () -> service.deactivate("admin-1", "admin-2"));

        verifyNoInteractions(tokenExchangeService, auditRepository);
        verify(auditWriter).recordRejected("admin-1", "admin-2", "ACTIVE", "LAST_ADMIN_PROTECTED");
        verify(entityManager).createNativeQuery("SELECT pg_advisory_xact_lock(719304821)");
    }

    @Test
    void deactivateUpdatesKeycloakProfileAndAuditForKeycloakUserId() {
        mockAdvisoryLock();
        User target = User.builder().userId("kc-target").role(ERole.STUDENT).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("kc-target")).thenReturn(Optional.of(target));
        when(tokenExchangeService.updateUser(eq("kc-target"), any(UserCreationParam.class)))
                .thenReturn(ResponseEntity.noContent().build());
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(auditRepository.save(any(AdminAccountAudit.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.deactivate("admin-1", "kc-target");

        assertEquals(EUserStatus.REMOVED, result.getStatus());
        verify(tokenExchangeService).updateUser(eq("kc-target"), any(UserCreationParam.class));
        verify(repository).save(target);
        verify(auditRepository).save(argThat(audit -> audit.getOutcome().equals("SUCCESS")
                && audit.getPreviousStatus().equals("ACTIVE") && audit.getResultingStatus().equals("REMOVED")));
    }

    @Test
    void keycloakFailureIsAuditedAndDoesNotChangeProfileStatus() {
        mockAdvisoryLock();
        User target = User.builder().userId("kc-failed").role(ERole.STUDENT).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("kc-failed")).thenReturn(Optional.of(target));
        when(tokenExchangeService.updateUser(eq("kc-failed"), any(UserCreationParam.class)))
                .thenThrow(new IllegalStateException("identity provider unavailable"));

        assertThrows(IllegalStateException.class, () -> service.deactivate("admin-1", "kc-failed"));

        assertEquals(EUserStatus.ACTIVE, target.getStatus());
        verify(auditWriter).recordFailure("admin-1", "kc-failed", "ACTIVE", "IDENTITY_PROVIDER_FAILURE");
        verify(repository, never()).save(any(User.class));
    }

    @Test
    void profilePersistenceFailureCompensatesKeycloakAndRecordsFailure() {
        mockAdvisoryLock();
        User target = User.builder().userId("kc-db-failed").role(ERole.STUDENT).status(EUserStatus.ACTIVE).build();
        when(repository.findByUserId("kc-db-failed")).thenReturn(Optional.of(target));
        when(tokenExchangeService.updateUser(eq("kc-db-failed"), any(UserCreationParam.class)))
                .thenReturn(ResponseEntity.noContent().build());
        when(repository.save(target)).thenThrow(new IllegalStateException("database write failed"));
        when(tokenExchangeService.enableUser("kc-db-failed")).thenReturn(ResponseEntity.noContent().build());

        assertThrows(IllegalStateException.class, () -> service.deactivate("admin-1", "kc-db-failed"));

        verify(tokenExchangeService).enableUser("kc-db-failed");
        verify(auditWriter).recordFailure("admin-1", "kc-db-failed", "ACTIVE", "IDENTITY_PROVIDER_FAILURE");
        verifyNoInteractions(auditRepository);
    }
}
