package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.identity.response.TokenUserExchangeResponse;
import com.techmap.profileservice.dto.message.NotificationEventMessage;
import com.techmap.profileservice.dto.request.UserRequest;
import com.techmap.profileservice.dto.response.UserResponse;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.EGender;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.messaging.NotificationStreamPublisher;
import com.techmap.profileservice.repository.FileRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceNotificationStreamTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private TokenExchangeService tokenExchangeService;
    @Mock
    private IdentityClient identityClient;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ErrorNormalizer errorNormalizer;
    @Mock
    private FileRepository fileRepository;
    @Mock
    private NotificationStreamPublisher notificationStreamPublisher;
    @Mock
    private UserCacheService userCacheService;

    @InjectMocks
    private UserService userService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerPublishesWelcomeEvent() {
        ReflectionTestUtils.setField(userService, "clientId", "client-id");
        ReflectionTestUtils.setField(userService, "clientSecret", "client-secret");

        UserRequest request = UserRequest.builder()
                .firstName("John")
                .lastName("Doe")
                .email("john@example.com")
                .username("johnny")
                .password("Secure@123")
                .gender(EGender.MALE)
                .role(ERole.STUDENT)
                .build();

        User mappedUser = User.builder()
                .email(request.getEmail())
                .username(request.getUsername())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .gender(request.getGender())
                .role(request.getRole())
                .status(EUserStatus.ACTIVE)
                .build();
        User savedUser = User.builder()
                .id("db-1")
                .userId("user-123")
                .email(request.getEmail())
                .username(request.getUsername())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .gender(request.getGender())
                .role(request.getRole())
                .status(EUserStatus.ACTIVE)
                .build();
        UserResponse userResponse = UserResponse.builder()
                .id("db-1")
                .username(savedUser.getUsername())
                .email(savedUser.getEmail())
                .firstName(savedUser.getFirstName())
                .lastName(savedUser.getLastName())
                .gender(savedUser.getGender())
                .role(savedUser.getRole())
                .status(savedUser.getStatus())
                .build();

        when(tokenExchangeService.getAccessTokenForClient(any(TokenClientExchangeParamRequest.class)))
                .thenReturn("token");
        when(identityClient.getRoleByName(eq("Bearer token"), eq("STUDENT")))
                .thenReturn(ResponseEntity.ok(RoleResponse.builder().id("role-1").name("STUDENT").build()));
        when(identityClient.createUser(eq("Bearer token"), any()))
                .thenReturn(ResponseEntity.created(URI.create("http://localhost/users/user-123")).build());
        when(identityClient.assignRoleForUser(eq("Bearer token"), eq("user-123"), any()))
                .thenReturn(ResponseEntity.ok().build());
        when(userMapper.toUser(request)).thenReturn(mappedUser);
        when(userRepository.save(mappedUser)).thenReturn(savedUser);
        when(userMapper.toUserResponse(savedUser)).thenReturn(userResponse);

        userService.register(request);

        ArgumentCaptor<NotificationEventMessage> captor = ArgumentCaptor.forClass(NotificationEventMessage.class);
        verify(notificationStreamPublisher).publish(captor.capture());
        NotificationEventMessage message = captor.getValue();

        assertThat(message.getTemplateKey()).isEqualTo("PROFILE_WELCOME");
        assertThat(message.getOriginService()).isEqualTo("profile-service");
        assertThat(message.getReceiverUserId()).isEqualTo("user-123");
        assertThat(message.getReferenceType()).isEqualTo("USER");
        assertThat(message.getReferenceId()).isEqualTo("user-123");
        assertThat(message.getMetadata()).containsEntry("name", "John Doe");
    }

    @Test
    void changePasswordPublishesPasswordChangedEvent() {
        ReflectionTestUtils.setField(userService, "clientId", "client-id");
        ReflectionTestUtils.setField(userService, "clientSecret", "client-secret");

        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user-123")
                .claim("preferred_username", "johnny")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        when(tokenExchangeService.getAccessTokenForClient(any(TokenClientExchangeParamRequest.class)))
                .thenReturn("client-token");
        when(identityClient.resetPassword(eq("Bearer client-token"), eq("user-123"), any()))
                .thenReturn(ResponseEntity.noContent().build());

        userService.changePassword("OldPass@123", "NewPass@123");

        ArgumentCaptor<NotificationEventMessage> captor = ArgumentCaptor.forClass(NotificationEventMessage.class);
        verify(notificationStreamPublisher).publish(captor.capture());
        NotificationEventMessage message = captor.getValue();

        assertThat(message.getTemplateKey()).isEqualTo("PASSWORD_CHANGED");
        assertThat(message.getOriginService()).isEqualTo("profile-service");
        assertThat(message.getReceiverUserId()).isEqualTo("user-123");
        assertThat(message.getReferenceType()).isEqualTo("USER");
        assertThat(message.getReferenceId()).isEqualTo("user-123");
        assertThat(message.getMetadata()).containsKey("changedAt");
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPasswordWithoutResettingIdentity() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
                .subject("user-123").claim("preferred_username", "johnny").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        when(tokenExchangeService.getTokenForUser(any()))
                .thenThrow(new com.techmap.profileservice.exception.AppException(
                        com.techmap.profileservice.exception.ErrorCode.INVALID_USERNAME_OR_PASSWORD));

        org.junit.jupiter.api.Assertions.assertThrows(
                com.techmap.profileservice.exception.AppException.class,
                () -> userService.changePassword("wrong", "NewPass@123"));
        verify(identityClient, never()).resetPassword(any(), any(), any());
    }

    @Test
    void forgotPasswordPublishesPasswordResetRequestedEvent() {
        ReflectionTestUtils.setField(userService, "clientId", "client-id");
        ReflectionTestUtils.setField(userService, "clientSecret", "client-secret");

        var identityUser = com.techmap.profileservice.dto.identity.response.UserResponse.builder()
                .id("user-123")
                .email("john@example.com")
                .username("johnny")
                .firstName("John")
                .lastName("Doe")
                .enabled(true)
                .build();

        when(tokenExchangeService.getAccessTokenForClient(any(TokenClientExchangeParamRequest.class)))
                .thenReturn("client-token");
        when(identityClient.getUserByEmail("Bearer client-token", "john@example.com"))
                .thenReturn(ResponseEntity.ok(List.of(identityUser)));
        when(identityClient.resetPasswordByEmail(eq("Bearer client-token"), eq("user-123"), any(String[].class)))
                .thenReturn(ResponseEntity.noContent().build());

        userService.forgotPassword("john@example.com");

        ArgumentCaptor<NotificationEventMessage> captor = ArgumentCaptor.forClass(NotificationEventMessage.class);
        verify(notificationStreamPublisher).publish(captor.capture());
        NotificationEventMessage message = captor.getValue();

        assertThat(message.getTemplateKey()).isEqualTo("PASSWORD_RESET_REQUESTED");
        assertThat(message.getOriginService()).isEqualTo("profile-service");
        assertThat(message.getReceiverUserId()).isEqualTo("user-123");
        assertThat(message.getReferenceType()).isEqualTo("USER");
        assertThat(message.getReferenceId()).isEqualTo("user-123");
        assertThat(message.getMetadata())
                .containsEntry("resetMethod", "EMAIL")
                .containsKey("requestedAt");
    }

    @Test
    void getMyProfileProvisionUserFromJwtWhenMissingInDatabase() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user-123")
                .claim("email", "jit@example.com")
                .claim("preferred_username", "jit-user")
                .claim("given_name", "Jit")
                .claim("family_name", "Provisioned")
                .claim("picture", "https://cdn.example.com/avatar.png")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("STUDENT"))));

        when(userRepository.findByUserId("user-123")).thenReturn(Optional.empty());
        when(userRepository.existsByUsername("jit-user")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User savedUser = invocation.getArgument(0);
            savedUser.setId("db-1");
            return savedUser;
        });
        when(userMapper.toUserResponse(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            return UserResponse.builder()
                    .id(user.getId())
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .firstName(user.getFirstName())
                    .lastName(user.getLastName())
                    .avatar(user.getAvatar())
                    .role(user.getRole())
                    .status(user.getStatus())
                    .build();
        });

        UserResponse response = userService.getMyProfile();

        assertThat(response.getUsername()).isEqualTo("jit-user");
        assertThat(response.getEmail()).isEqualTo("jit@example.com");
        assertThat(response.getFirstName()).isEqualTo("Jit");
        assertThat(response.getLastName()).isEqualTo("Provisioned");
        assertThat(response.getAvatar()).isEqualTo("https://cdn.example.com/avatar.png");
        assertThat(response.getRole()).isEqualTo(ERole.STUDENT);
        assertThat(response.getStatus()).isEqualTo(EUserStatus.ACTIVE);
        verify(userCacheService).evictUserCache("user-123");
    }

    @Test
    void getMyProfileSyncsExistingUserWithJwtClaims() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user-123")
                .claim("email", "updated@example.com")
                .claim("name", "Updated Name")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ADMIN"))));

        User existingUser = User.builder()
                .id("db-1")
                .userId("user-123")
                .username("existing-user")
                .email("old@example.com")
                .firstName("Old")
                .lastName("Profile")
                .role(ERole.STUDENT)
                .status(EUserStatus.ACTIVE)
                .build();

        when(userRepository.findByUserId("user-123")).thenReturn(Optional.of(existingUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userMapper.toUserResponse(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            return UserResponse.builder()
                    .id(user.getId())
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .firstName(user.getFirstName())
                    .lastName(user.getLastName())
                    .role(user.getRole())
                    .status(user.getStatus())
                    .build();
        });

        UserResponse response = userService.getMyProfile();

        assertThat(response.getEmail()).isEqualTo("updated@example.com");
        assertThat(response.getFirstName()).isEqualTo("Updated");
        assertThat(response.getLastName()).isEqualTo("Name");
        assertThat(response.getRole()).isEqualTo(ERole.ADMIN);
        verify(userCacheService).evictUserCache("user-123");
        verify(userRepository, never()).existsByUsername(any());
    }
}