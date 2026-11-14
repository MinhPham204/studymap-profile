package com.techmap.profileservice.service.user;

import com.techmap.profileservice.dto.ApiResponse;
import com.techmap.profileservice.dto.file.response.FileResponse;
import com.techmap.profileservice.dto.identity.request.AssignRoleParam;
import com.techmap.profileservice.dto.identity.request.Credential;
import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.dto.message.NotificationEventMessage;
import com.techmap.profileservice.dto.request.LoginRequestDto;
import com.techmap.profileservice.dto.request.UpdateProfileRequest;
import com.techmap.profileservice.dto.request.UserRequest;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.UserEmailResponse;
import com.techmap.profileservice.dto.response.UserResponse;
import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.messaging.NotificationStreamPublisher;
import com.techmap.profileservice.repository.FileRepository;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.repository.payment.PaymentClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import feign.FeignException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserService implements IUserService {
    UserRepository userRepository;
    TokenExchangeService tokenExchangeService;
    IdentityClient identityClient;
    UserMapper userMapper;
    ErrorNormalizer errorNormalizer;
    FileRepository fileRepository;
    NotificationStreamPublisher notificationStreamPublisher;
    UserCacheService userCacheService;
    PaymentClient paymentClient;
    InvitationRepository invitationRepository;

    @Value("${idp.client-id}")
    @NonFinal
    String clientId;

    @Value("${idp.client-secret}")
    @NonFinal
    String clientSecret;

    /*
     * This method is used for forgot password
     * s1: get client token from Identity Provider
     * s2: get current user by email form keycloak
     * s3: create actions
     * s4: send request reset password by email
     */
    @Override
    public void forgotPassword(String email) {
        try {
            // s1: Lấy access token của client từ Identity Provider (qua client credentials
            // flow)
            var tokenClient = tokenExchangeService.getAccessTokenForClient(
                    TokenClientExchangeParamRequest.builder()
                            .grant_type("client_credentials")
                            .client_id(clientId)
                            .client_secret(clientSecret)
                            .build());
            // s2: Lấy thông tin user theo email từ keycloak
            List<com.techmap.profileservice.dto.identity.response.UserResponse> response = identityClient
                    .getUserByEmail("Bearer " + tokenClient, email).getBody();
            log.info("body email {}", response);

            com.techmap.profileservice.dto.identity.response.UserResponse userResponse = response.stream()
                    .filter(u -> u.getEmail().equalsIgnoreCase(email))
                    .findFirst()
                    .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND_WITH_EMAIL));

            // s3: Tạo actions body
            String[] actions = new String[] { "UPDATE_PASSWORD" };
            // s4: send request reset password by email
            identityClient.resetPasswordByEmail("Bearer " + tokenClient,
                    userResponse.getId(), actions);

        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    /*
     * This method is used for change password
     * s1: get client token from Identity Provider
     * s2: get current user from context/session
     * s3: update user on Identity Provider
     */
    @Override
    public void changePassword(String currentPassword, String newPassword) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        var jwt = extractJwt(authentication);
        String username = jwt == null ? null : jwt.getClaimAsString("preferred_username");
        if (username == null || currentPassword == null || currentPassword.isBlank()
                || !validateUserPassword(username, currentPassword)) {
            throw new AppException(ErrorCode.INVALID_USERNAME_OR_PASSWORD);
        }
        try {
            var tokenClient = tokenExchangeService.getAccessTokenForClient(
                    TokenClientExchangeParamRequest.builder()
                            .grant_type("client_credentials")
                            .client_id(clientId)
                            .client_secret(clientSecret)
                            .build());
            String userId = SecurityContextHolder.getContext().getAuthentication().getName();
            identityClient.resetPassword(
                    "Bearer " + tokenClient,
                    userId,
                    Credential.builder()
                            .type("password")
                            .temporary(false)
                            .value(newPassword)
                            .build());
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    /*
     * This method is used for registering a new user
     * s1: get client token from Identity Provider
     * s2: get role by name on Identity Provider
     * s3: create user on Identity Provider
     * s4: extract created user's ID
     * s5: assign role for user
     * s6: save user information into the local database
     * s7: return user response DTO
     */
    public UserResponse register(UserRequest request) {
        try {
            // s1: Lấy access token của client từ Identity Provider (qua client credentials
            // flow)
            var token = tokenExchangeService.getAccessTokenForClient(TokenClientExchangeParamRequest
                    .builder()
                    .grant_type("client_credentials")
                    .client_id(clientId)
                    .client_secret(clientSecret)
                    .build());
            // s2: get role by name on Identity Provider
            var response = identityClient.getRoleByName("Bearer " + token, request.getRole().name());
            String roleId = response.getBody().getId();
            String roleName = response.getBody().getName();

            // s3: Tạo user mới trên Identity Provider
            var creationResponse = identityClient.createUser(
                    "Bearer " + token,
                    UserCreationParam.builder()
                            .username(request.getUsername())
                            .firstName(request.getFirstName())
                            .lastName(request.getLastName())
                            .email(request.getEmail())
                            .enabled(true)
                            .emailVerified(false)
                            .credentials(List.of(Credential.builder()
                                    .type("password")
                                    .temporary(false)
                                    .value(request.getPassword())
                                    .build()))
                            .build());

            // s4: extract created user's ID
            String userId = extractUserId(creationResponse);

            // s5: assign role for user
            identityClient.assignRoleForUser("Bearer " + token, userId, List.of(new AssignRoleParam(roleId, roleName)));

            // s6: Tạo user trong cơ sở dữ liệu nội bộ
            User user = userMapper.toUser(request);
            user.setUserId(userId);
            user.setGender(request.getGender());
            user.setStatus(EUserStatus.ACTIVE);
            user.setRole(request.getRole());
            user.setJoinAt(LocalDateTime.now());
            // Lưu thông tin user vào database
            User userResponse = userRepository.save(user);

            // s7: Eagerly provision free subscription in payment-service (best-effort)
            try {
                paymentClient.provisionFree(new PaymentClient.ProvisionFreeRequest(userId));
            } catch (Exception e) {
                log.warn("Failed to provision free subscription for user {}, will be provisioned lazily: {}", userId, e.getMessage());
            }

            // s8: Publish PROFILE_WELCOME notification event
            notificationStreamPublisher.publish(
                    NotificationEventMessage.builder()
                            .templateKey("PROFILE_WELCOME")
                            .originService("profile-service")
                            .receiverUserId(userId)
                            .referenceType("USER")
                            .referenceId(userId)
                            .metadata(Map.of("name", request.getFirstName() + " " + request.getLastName()))
                            .build());

            // s9: Trả về DTO chứa thông tin user
            return userMapper.toUserResponse(userResponse);
        } catch (FeignException exception) {
            log.error(exception.getMessage());
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    @Override
    public UserResponse getMyProfile() {
        return userMapper.toUserResponse(getCurrentUser());
    }

    /*
     * This method is used for updating the current user's information
     * s1: get current logged-in user from context
     * s2: update user information in the local database
     * s3: return updated user response DTO
     */
    @Override
    public UserResponse updateUser(UpdateProfileRequest request) {
        // s1: Lấy thông tin user hiện tại từ context/session
        User user = getCurrentUser();

        // s2: Cập nhật thông tin user trong cơ sở dữ liệu nội bộ
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setGender(request.getGender());
        if (request.getAvatarUrl() != null) {
            user.setAvatar(request.getAvatarUrl());
        }

        User updatedUser = userRepository.save(user);
        userCacheService.evictUserCache(updatedUser.getUserId());

        // s3: Trả về DTO chứa thông tin user đã được cập nhật
        return userMapper.toUserResponse(updatedUser);
    }

    @Override
    public void removeUser(String id) {
        try {
            User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
            // Cập nhật thông tin user trên Identity Provider
            // Lấy access token của client từ Identity Provider (qua client credentials
            // flow)
            var tokenClient = tokenExchangeService.getAccessTokenForClient(
                    TokenClientExchangeParamRequest.builder()
                            .grant_type("client_credentials")
                            .client_id(clientId)
                            .client_secret(clientSecret)
                            .build());
            identityClient.updateUser(
                    "Bearer " + tokenClient,
                    user.getUserId(),
                    UserCreationParam.builder()
                            .enabled(false)
                            .build());
            // cap nhat noi bo
            user.setStatus(EUserStatus.REMOVED);
            userRepository.save(user);
            userCacheService.evictUserCache(user.getUserId());
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    @Override
    public String uploadAvatar(MultipartFile file) {
        try {
            ApiResponse<FileResponse> fileResponse = fileRepository.uploadFile(file);
            User user = getCurrentUser();
            String avatarUrl = fileResponse.getResult().getUrl();
            if (avatarUrl != null) {
                user.setAvatar(avatarUrl);
                String userId = user.getUserId();
                userCacheService.evictUserCache(userId);
                return userRepository.save(user).getAvatar();
            } else
                throw new AppException(ErrorCode.UPDATE_AVATAR_FAILED);
        } catch (FeignException exception) {
            throw errorNormalizer.handleKeyCloakException(exception);
        }
    }

    @Override
    public List<UserEmailResponse> getUserByIds(List<String> userIds) {
        return userRepository.findAllByUserIdIn(userIds)
                .stream().map(user -> {
                    return UserEmailResponse.builder()
                            .userId(user.getUserId())
                            .email(user.getEmail()).name(user.getFirstName() + " " + user.getLastName())
                            .avatar(user.getAvatar()).build();
                }).toList();
    }

    @Override
    public PageResponse<UserEmailResponse> findUserByEmailAndUserId(
            int page,
            int size,
            String email,
            String userId,
            ERole role) {
        if (!Objects.equals(userId, "")) {
            User user = userRepository.findByUserId(userId)
                    .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
            UserEmailResponse userEmailResponse = UserEmailResponse.builder()
                    .email(user.getEmail()).name(user.getFirstName() + " " + user.getLastName())
                    .avatar(user.getAvatar()).build();
            return PageResponse.<UserEmailResponse>builder()
                    .data(List.of(userEmailResponse))
                    .build();
        }
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<User> users = userRepository.findByEmailContainingIgnoreCaseAndRole(email, role, pageRequest);
        List<UserEmailResponse> userEmailResponses = users.getContent().stream().map(
                user -> UserEmailResponse.builder().email(user.getEmail()).userId(user.getUserId())
                        .avatar(user.getAvatar()).name(user.getFirstName() + " " + user.getLastName()).build())
                .collect(Collectors.toList());
        return PageResponse.<UserEmailResponse>builder()
                .currentPage(users.getNumber())
                .totalElements(users.getTotalElements())
                .data(userEmailResponses)
                .build();
    }

    @Override
    public UserResponse findUserById(String userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        return userMapper.toUserResponse(user);
    }

    private String extractUserId(ResponseEntity<?> response) {
        String location = response.getHeaders().get("Location").getFirst();
        String[] splitStr = location.split("/");
        return splitStr[splitStr.length - 1];
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        String userId = authentication.getName();
        Jwt jwt = extractJwt(authentication);

        return userRepository.findByUserId(userId)
                .map(user -> syncCurrentUserFromToken(user, authentication, jwt))
                .orElseGet(() -> provisionCurrentUserFromTokenIfAllowed(authentication, jwt, userId));
    }

    public User getUserById(String userId) {
        return userCacheService.getUserById(userId);
    }

    private boolean validateUserPassword(String username, String password) {
        try {
            tokenExchangeService.getTokenForUser(LoginRequestDto.builder()
                    .username(username)
                    .password(password)
                    .build());
            return true;
        } catch (AppException e) {
            if (e.getErrorCode() == ErrorCode.INVALID_USERNAME_OR_PASSWORD
                    || e.getErrorCode() == ErrorCode.UNAUTHENTICATED) {
                return false;
            }
            throw e;
        }
    }

    private Jwt extractJwt(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            return jwt;
        }
        throw new AppException(ErrorCode.UNAUTHENTICATED);
    }

    private User syncCurrentUserFromToken(User user, Authentication authentication, Jwt jwt) {
        boolean changed = false;

        String email = resolveEmail(jwt);
        if (hasText(email) && !email.equalsIgnoreCase(user.getEmail())) {
            user.setEmail(email);
            changed = true;
        }

        String firstName = resolveFirstName(jwt);
        if (hasText(firstName) && !Objects.equals(firstName, user.getFirstName())) {
            user.setFirstName(firstName);
            changed = true;
        }

        String lastName = resolveLastName(jwt);
        if (hasText(lastName) && !Objects.equals(lastName, user.getLastName())) {
            user.setLastName(lastName);
            changed = true;
        }

        String avatar = jwt.getClaimAsString("picture");
        if (!hasText(user.getAvatar()) && hasText(avatar)) {
            user.setAvatar(avatar);
            changed = true;
        }

        if (!hasText(user.getUsername())) {
            user.setUsername(generateUniqueUsername(resolveUsername(jwt, userIdFallback(user.getUserId()), email)));
            changed = true;
        }

        ERole role = extractRole(authentication);
        if (role != null && role != user.getRole()) {
            user.setRole(role);
            changed = true;
        }

        if (user.getStatus() == null) {
            user.setStatus(EUserStatus.ACTIVE);
            changed = true;
        }

        if (user.getJoinAt() == null) {
            user.setJoinAt(LocalDateTime.now());
            changed = true;
        }

        if (!changed) {
            return user;
        }

        User savedUser = userRepository.save(user);
        userCacheService.evictUserCache(savedUser.getUserId());
        return savedUser;
    }

    private User provisionCurrentUserFromToken(Authentication authentication, Jwt jwt, String userId) {
        String email = resolveEmail(jwt);
        if (!hasText(email)) {
            throw new AppException(ErrorCode.USER_NOT_FOUND_WITH_EMAIL);
        }

        User user = User.builder()
                .userId(userId)
                .username(generateUniqueUsername(resolveUsername(jwt, userId, email)))
                .email(email)
                .firstName(resolveFirstName(jwt))
                .lastName(resolveLastName(jwt))
                .avatar(jwt.getClaimAsString("picture"))
                .status(EUserStatus.ACTIVE)
                .role(extractRequiredRole(authentication))
                .joinAt(LocalDateTime.now())
                .build();

        try {
            User savedUser = userRepository.save(user);
            userCacheService.evictUserCache(savedUser.getUserId());
            log.info("Provisioned local profile for authenticated user {}", userId);
            return savedUser;
        } catch (DataIntegrityViolationException exception) {
            log.info("Local profile already provisioned concurrently for user {}", userId);
            return userRepository.findByUserId(userId)
                    .orElseThrow(() -> exception);
        }
    }

    private User provisionCurrentUserFromTokenIfAllowed(Authentication authentication, Jwt jwt, String userId) {
        ERole role = extractRequiredRole(authentication);
        if (role == ERole.ADMIN) {
            return provisionCurrentUserFromToken(authentication, jwt, userId);
        }

        Invitation invitation = findPendingInvitationForAuthenticatedUser(userId, resolveEmail(jwt));
        if (role != invitation.getRole()) {
            throw new AppException(ErrorCode.ACCESS_DENIED);
        }
        if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            invitation.setStatus(EInvitationStatus.EXPIRED);
            invitationRepository.save(invitation);
            throw new AppException(ErrorCode.INVITATION_EXPIRED);
        }

        User user = provisionInvitedCurrentUserFromToken(invitation, jwt, userId);
        invitation.setInvitedUserId(userId);
        invitation.setStatus(EInvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(LocalDateTime.now());
        invitationRepository.save(invitation);
        return user;
    }

    private Invitation findPendingInvitationForAuthenticatedUser(String userId, String email) {
        return invitationRepository.findFirstByInvitedUserIdAndStatus(userId, EInvitationStatus.PENDING)
                .or(() -> hasText(email)
                        ? invitationRepository.findFirstByEmailIgnoreCaseAndStatus(email, EInvitationStatus.PENDING)
                        : java.util.Optional.empty())
                .orElseThrow(() -> new AppException(ErrorCode.ACCESS_DENIED));
    }

    private User provisionInvitedCurrentUserFromToken(Invitation invitation, Jwt jwt, String userId) {
        String email = firstNonBlank(resolveEmail(jwt), invitation.getEmail());
        User user = User.builder()
                .userId(userId)
                .username(generateUniqueUsername(resolveUsername(jwt, userId, email)))
                .email(email)
                .firstName(resolveFirstName(jwt))
                .lastName(resolveLastName(jwt))
                .avatar(jwt.getClaimAsString("picture"))
                .status(EUserStatus.ACTIVE)
                .role(invitation.getRole())
                .joinAt(LocalDateTime.now())
                .build();

        try {
            User savedUser = userRepository.save(user);
            userCacheService.evictUserCache(savedUser.getUserId());
            log.info("Provisioned invited local profile for authenticated user {}", userId);
            return savedUser;
        } catch (DataIntegrityViolationException exception) {
            log.info("Local profile already provisioned concurrently for invited user {}", userId);
            return userRepository.findByUserId(userId)
                    .orElseThrow(() -> exception);
        }
    }

    private ERole extractRequiredRole(Authentication authentication) {
        ERole role = extractRole(authentication);
        if (role == null) {
            throw new AppException(ErrorCode.ACCESS_DENIED);
        }
        return role;
    }

    private ERole extractRole(Authentication authentication) {
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            try {
                return ERole.valueOf(authority.getAuthority());
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private String resolveEmail(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (hasText(email)) {
            return email.trim();
        }

        String preferredUsername = jwt.getClaimAsString("preferred_username");
        return isEmailLike(preferredUsername) ? preferredUsername.trim() : null;
    }

    private String resolveUsername(Jwt jwt, String userId, String email) {
        return firstNonBlank(
                jwt.getClaimAsString("preferred_username"),
                extractEmailPrefix(email),
                "user-" + userIdFallback(userId));
    }

    private String resolveFirstName(Jwt jwt) {
        return firstNonBlank(jwt.getClaimAsString("given_name"), extractFirstName(jwt.getClaimAsString("name")));
    }

    private String resolveLastName(Jwt jwt) {
        return firstNonBlank(jwt.getClaimAsString("family_name"), extractLastName(jwt.getClaimAsString("name")));
    }

    private String generateUniqueUsername(String baseUsername) {
        String normalized = hasText(baseUsername) ? baseUsername.trim() : "user";
        if (!userRepository.existsByUsername(normalized)) {
            return normalized;
        }

        for (int suffix = 1; suffix <= 1000; suffix++) {
            String candidate = normalized + suffix;
            if (!userRepository.existsByUsername(candidate)) {
                return candidate;
            }
        }

        throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION);
    }

    private String extractEmailPrefix(String email) {
        if (!hasText(email)) {
            return null;
        }
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return email;
        }
        return email.substring(0, atIndex);
    }

    private String extractFirstName(String fullName) {
        if (!hasText(fullName)) {
            return null;
        }
        String trimmed = fullName.trim();
        int firstSpaceIndex = trimmed.indexOf(' ');
        return firstSpaceIndex < 0 ? trimmed : trimmed.substring(0, firstSpaceIndex);
    }

    private String extractLastName(String fullName) {
        if (!hasText(fullName)) {
            return null;
        }
        String trimmed = fullName.trim();
        int firstSpaceIndex = trimmed.indexOf(' ');
        if (firstSpaceIndex < 0 || firstSpaceIndex == trimmed.length() - 1) {
            return null;
        }
        return trimmed.substring(firstSpaceIndex + 1).trim();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private boolean isEmailLike(String value) {
        return hasText(value) && value.contains("@");
    }

    private String userIdFallback(String userId) {
        if (!hasText(userId)) {
            return "anonymous";
        }
        return userId.length() <= 8 ? userId : userId.substring(0, 8);
    }
}
