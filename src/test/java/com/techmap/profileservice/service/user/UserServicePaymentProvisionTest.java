package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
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
import com.techmap.profileservice.repository.payment.PaymentClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServicePaymentProvisionTest {

    @Mock private UserRepository userRepository;
    @Mock private TokenExchangeService tokenExchangeService;
    @Mock private IdentityClient identityClient;
    @Mock private UserMapper userMapper;
    @Mock private ErrorNormalizer errorNormalizer;
    @Mock private FileRepository fileRepository;
    @Mock private NotificationStreamPublisher notificationStreamPublisher;
    @Mock private UserCacheService userCacheService;
    @Mock private PaymentClient paymentClient;

    @InjectMocks
    private UserService userService;

    private void setupClientId() {
        ReflectionTestUtils.setField(userService, "clientId", "client-id");
        ReflectionTestUtils.setField(userService, "clientSecret", "client-secret");
    }

    private UserRequest buildRequest() {
        return UserRequest.builder()
                .firstName("Jane").lastName("Doe")
                .email("jane@example.com").username("janedoe")
                .password("Pass@123").gender(EGender.FEMALE).role(ERole.STUDENT)
                .build();
    }

    private void stubKeycloakAndRepo(UserRequest request, String userId) {
        when(tokenExchangeService.getAccessTokenForClient(any(TokenClientExchangeParamRequest.class)))
                .thenReturn("token");
        when(identityClient.getRoleByName(eq("Bearer token"), eq("STUDENT")))
                .thenReturn(ResponseEntity.ok(RoleResponse.builder().id("role-1").name("STUDENT").build()));
        when(identityClient.createUser(eq("Bearer token"), any()))
                .thenReturn(ResponseEntity.created(URI.create("http://localhost/users/" + userId)).build());
        when(identityClient.assignRoleForUser(eq("Bearer token"), eq(userId), any()))
                .thenReturn(ResponseEntity.ok().build());

        User mappedUser = User.builder().email(request.getEmail()).username(request.getUsername())
                .firstName(request.getFirstName()).lastName(request.getLastName())
                .gender(request.getGender()).role(request.getRole()).build();
        User savedUser = User.builder().id("db-1").userId(userId).email(request.getEmail())
                .username(request.getUsername()).firstName(request.getFirstName())
                .lastName(request.getLastName()).gender(request.getGender())
                .role(request.getRole()).status(EUserStatus.ACTIVE).build();
        UserResponse userResponse = UserResponse.builder().id("db-1").username(savedUser.getUsername())
                .email(savedUser.getEmail()).build();

        when(userMapper.toUser(request)).thenReturn(mappedUser);
        when(userRepository.save(mappedUser)).thenReturn(savedUser);
        when(userMapper.toUserResponse(savedUser)).thenReturn(userResponse);
    }

    @Test
    void register_callsProvisionFreeWithCorrectUserId() {
        setupClientId();
        UserRequest request = buildRequest();
        stubKeycloakAndRepo(request, "user-abc");

        userService.register(request);

        ArgumentCaptor<PaymentClient.ProvisionFreeRequest> captor =
                ArgumentCaptor.forClass(PaymentClient.ProvisionFreeRequest.class);
        verify(paymentClient).provisionFree(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo("user-abc");
    }

    @Test
    void register_succeedsEvenWhenPaymentClientThrowsFeignException() {
        setupClientId();
        UserRequest request = buildRequest();
        stubKeycloakAndRepo(request, "user-xyz");

        doThrow(mock(FeignException.class)).when(paymentClient).provisionFree(any());

        UserResponse result = userService.register(request);

        assertThat(result).isNotNull();
        verify(notificationStreamPublisher).publish(any());
    }
}
