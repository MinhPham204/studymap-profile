package com.techmap.profileservice.service.invitation;

import com.techmap.profileservice.dto.identity.request.AssignRoleParam;
import com.techmap.profileservice.dto.identity.request.Credential;
import com.techmap.profileservice.dto.identity.request.TokenClientExchangeParamRequest;
import com.techmap.profileservice.dto.identity.request.UserCreationParam;
import com.techmap.profileservice.dto.identity.response.RoleResponse;
import com.techmap.profileservice.dto.request.AcceptInvitationOAuthRequest;
import com.techmap.profileservice.dto.request.AcceptInvitationRequest;
import com.techmap.profileservice.dto.request.CreateInvitationRequest;
import com.techmap.profileservice.dto.response.InvitationResponse;
import com.techmap.profileservice.dto.response.PageResponse;
import com.techmap.profileservice.dto.response.ValidateTokenResponse;
import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.EGender;
import com.techmap.profileservice.enums.EInvitationStatus;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.exception.ErrorNormalizer;
import com.techmap.profileservice.mapper.InvitationMapper;
import com.techmap.profileservice.mapper.UserMapper;
import com.techmap.profileservice.repository.IEmailService;
import com.techmap.profileservice.repository.InvitationRepository;
import com.techmap.profileservice.repository.UserRepository;
import com.techmap.profileservice.repository.identity.IdentityClient;
import com.techmap.profileservice.service.identity.TokenExchangeService;
import com.techmap.profileservice.service.user.AdminAuditEventProjector;
import com.techmap.profileservice.utils.InvitationTokenUtils;
import feign.FeignException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InvitationService implements IInvitationService {
  InvitationRepository invitationRepository;
  InvitationMapper invitationMapper;
  IdentityClient identityClient;
  TokenExchangeService tokenExchangeService;
  ErrorNormalizer errorNormalizer;
  UserRepository userRepository;
  IEmailService emailService;
  UserMapper userMapper;
  AdminAuditEventProjector auditEventProjector;

  @Value("${idp.client-id}")
  @NonFinal
  String clientId;

  @Value("${idp.client-secret}")
  @NonFinal
  String clientSecret;

  @Override
  @Transactional
  public InvitationResponse createInvitation(CreateInvitationRequest request, String createdBy) {
    // check role
    validateInvitableRole(request.getRole());

    // find duplicate email
    LocalDateTime now = LocalDateTime.now();
    List<Invitation> pendingInvitations = invitationRepository.findByEmailAndStatus(
        request.getEmail(), EInvitationStatus.PENDING);

    for (Invitation pending : pendingInvitations) {
      if (pending.getExpiresAt().isAfter(now)) {
        throw new AppException(ErrorCode.INVITATION_ALREADY_EXISTS);
      }
      markExpired(pending);
    }

    // generate token and set expire time
    String rawToken = InvitationTokenUtils.generateToken();
    String tokenHash = InvitationTokenUtils.sha256(rawToken);
    LocalDateTime expiresAt = now.plusHours(24);
    String invitedUserId = provisionInvitedIdentity(request.getEmail(), request.getRole());

    Invitation invitation = Invitation.builder()
        .email(request.getEmail())
        .role(request.getRole())
        .status(EInvitationStatus.PENDING)
        .tokenHash(tokenHash)
        .expiresAt(expiresAt)
        .createdBy(createdBy)
        .invitedUserId(invitedUserId)
        .build();

    Invitation savedInvitation = invitationRepository.save(invitation);

    // send email
    String inviteLink = "https://roadmap.memap.id.vn/invite?token=" + rawToken;

    String contentEmail = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <title>You're invited</title>
        </head>
        <body style="font-family: Arial, sans-serif; background-color:#f6f8fb; padding:20px;">
        
          <div style="max-width:600px; margin:auto; background:#ffffff; padding:30px; border-radius:12px; box-shadow:0 2px 10px rgba(0,0,0,0.05);">
        
            <h2 style="color:#333;">🎉 You're invited to join Roadmap App</h2>
        
            <p style="font-size:14px; color:#555;">
              You have been invited to join our platform. Click the button below to accept the invitation and set up your account.
            </p>
        
            <div style="text-align:center; margin:30px 0;">
              <a href="%s"
                 style="background:#4f46e5; color:#fff; padding:12px 24px; text-decoration:none;
                        border-radius:8px; font-weight:bold; display:inline-block;">
                Accept Invitation
              </a>
            </div>
        
            <p style="font-size:12px; color:#888;">
              If the button doesn't work, copy and paste this link into your browser:
            </p>
        
            <p style="font-size:12px; word-break:break-all; color:#4f46e5;">
              %s
            </p>
        
            <hr style="margin:20px 0; border:none; border-top:1px solid #eee;" />
        
            <p style="font-size:11px; color:#aaa;">
              This link will expire in 24 hours. If you did not expect this email, you can ignore it.
            </p>
        
          </div>
        
        </body>
        </html>
        """.formatted(inviteLink, inviteLink);

    emailService.sendHtmlEmail(
            request.getEmail(),
            "🎉 You're invited to Roadmap App",
            contentEmail
    );
    projectInvitation(savedInvitation, createdBy, "INVITATION_CREATE", null);

//    InvitationEventMessage invitationEvent = InvitationEventMessage.builder()
//        .email(savedInvitation.getEmail())
//        .role(savedInvitation.getRole())
//        .token(rawToken)
//        .expiresAt(savedInvitation.getExpiresAt())
//        .originService("profile-service")
//        .templateKey("INVITATION_CREATED")
//        .build();

//    notificationStreamPublisher.publish(
//        NotificationEventMessage.builder()
//            .templateKey(invitationEvent.getTemplateKey())
//            .originService(invitationEvent.getOriginService())
//            .receiverUserId(savedInvitation.getInvitedUserId())
//            .referenceType("INVITATION")
//            .referenceId(savedInvitation.getId())
//            .metadata(Map.of(
//                "email", invitationEvent.getEmail(),
//                "role", invitationEvent.getRole().name(),
//                "token", invitationEvent.getToken(),
//                "expiresAt", invitationEvent.getExpiresAt().toString()))
//            .build());

    return invitationMapper.toInvitationResponse(savedInvitation);
  }

  @Override
  @Transactional
  public ValidateTokenResponse validateToken(String token) {
    Invitation invitation = getInvitationByRawToken(token);
    ensurePendingAndNotExpired(invitation);

    return ValidateTokenResponse.builder()
        .valid(true)
        .email(invitation.getEmail())
        .role(invitation.getRole())
        .expiresAt(invitation.getExpiresAt())
        .build();
  }

  @Override
  @Transactional
  public void acceptInvitation(AcceptInvitationRequest request) {
    Invitation invitation = getInvitationByRawToken(request.getToken());
    ensurePendingAndNotExpired(invitation);

    String invitedUserId = ensureInvitedIdentity(invitation);
    updateInvitedIdentityForPasswordAccept(invitedUserId, request, invitation.getEmail());
    setPassword(invitedUserId, request.getPassword());
    enableInvitedIdentity(invitedUserId);
    createLocalUserIfAbsent(
        invitation,
        request.getFirstName(),
        request.getLastName(),
        request.getGender(),
        request.getUsername(),
        invitation.getEmail());

    invitation.setStatus(EInvitationStatus.ACCEPTED);
    invitation.setAcceptedAt(LocalDateTime.now());
    invitationRepository.save(invitation);
  }


  @Override
  @Transactional
  public void acceptInvitationOAuth(AcceptInvitationOAuthRequest request, String authenticatedUserId) {
    Invitation invitation = getInvitationByRawToken(request.getToken());
    ensurePendingAndNotExpired(invitation);

    if (!Objects.equals(invitation.getInvitedUserId(), authenticatedUserId)) {
      throw new AppException(ErrorCode.ACCESS_DENIED);
    }

    enableInvitedIdentity(invitation.getInvitedUserId());

    Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    String email = jwt.getClaimAsString("email");
    String firstName = firstNonBlank(
        request.getFirstName(),
        jwt.getClaimAsString("given_name"));
    String lastName = firstNonBlank(
        request.getLastName(),
        jwt.getClaimAsString("family_name"));

    createLocalUserIfAbsent(
        invitation,
        firstName,
        lastName,
        request.getGender(),
        jwt.getClaimAsString("preferred_username"),
        firstNonBlank(email, invitation.getEmail()));

    invitation.setStatus(EInvitationStatus.ACCEPTED);
    invitation.setAcceptedAt(LocalDateTime.now());
    invitationRepository.save(invitation);
  }

  @Override
  @Transactional
  public void revokeInvitation(String invitationId, String revokedBy) {
    Invitation invitation = invitationRepository.findById(invitationId)
        .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));

    if (invitation.getStatus() != EInvitationStatus.PENDING) {
      throw new AppException(ErrorCode.INVITATION_REVOKED);
    }

    if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
      markExpired(invitation);
      throw new AppException(ErrorCode.INVITATION_EXPIRED);
    }

    invitation.setStatus(EInvitationStatus.REVOKED);
    invitation.setRevokedAt(LocalDateTime.now());
    invitation.setRevokedBy(revokedBy);
    invitationRepository.save(invitation);
    projectInvitation(invitation, revokedBy, "INVITATION_REVOKE", EInvitationStatus.PENDING.name());
  }

  @Override
  public InvitationResponse resendInvitation(String invitationId, String resendBy) {
      Invitation invitation = invitationRepository.findById(invitationId)
              .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));

      if(invitation.getStatus() == EInvitationStatus.ACCEPTED) {
        throw new AppException(ErrorCode.INVITATION_ALREADY_ACCEPTED);
      }

      if(invitation.getStatus() == EInvitationStatus.REVOKED) {
        throw new AppException(ErrorCode.INVITATION_REVOKED);
      }

      if(invitation.getStatus() == EInvitationStatus.PENDING) {
        throw new AppException(ErrorCode.INVITATION_PENDING);
      }

      // generate new token
      String rawToken = InvitationTokenUtils.generateToken();
      String hashToken = InvitationTokenUtils.sha256(rawToken);
      LocalDateTime expiresAt = LocalDateTime.now().plusHours(24);

      invitation.setTokenHash(hashToken);
      invitation.setExpiresAt(expiresAt);
      invitation.setStatus(EInvitationStatus.PENDING);
      invitation.setCreatedBy(resendBy);
      ensureInvitedIdentity(invitation);

      // send email
    String inviteLink = "https://roadmap.memap.id.vn/invite?token=" + rawToken;

    String contentEmail = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <title>You're invited</title>
        </head>
        <body style="font-family: Arial, sans-serif; background-color:#f6f8fb; padding:20px;">
        
          <div style="max-width:600px; margin:auto; background:#ffffff; padding:30px; border-radius:12px; box-shadow:0 2px 10px rgba(0,0,0,0.05);">
        
            <h2 style="color:#333;">🎉 You're invited to join Roadmap App</h2>
        
            <p style="font-size:14px; color:#555;">
              You have been invited to join our platform. Click the button below to accept the invitation and set up your account.
            </p>
        
            <div style="text-align:center; margin:30px 0;">
              <a href="%s"
                 style="background:#4f46e5; color:#fff; padding:12px 24px; text-decoration:none;
                        border-radius:8px; font-weight:bold; display:inline-block;">
                Accept Invitation
              </a>
            </div>
        
            <p style="font-size:12px; color:#888;">
              If the button doesn't work, copy and paste this link into your browser:
            </p>
        
            <p style="font-size:12px; word-break:break-all; color:#4f46e5;">
              %s
            </p>
        
            <hr style="margin:20px 0; border:none; border-top:1px solid #eee;" />
        
            <p style="font-size:11px; color:#aaa;">
              This link will expire in 24 hours. If you did not expect this email, you can ignore it.
            </p>
        
          </div>
        
        </body>
        </html>
        """.formatted(inviteLink, inviteLink);

      emailService.sendHtmlEmail(
              invitation.getEmail(),
              "🎉 You're invited to Roadmap App",
              contentEmail
      );

      // update object
      Invitation updatedInvitation = invitationRepository.save(invitation);
      projectInvitation(updatedInvitation, resendBy, "INVITATION_RESEND", EInvitationStatus.EXPIRED.name());

      return invitationMapper.toInvitationResponse(updatedInvitation);
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<InvitationResponse> listInvitations(EInvitationStatus status, String email, int page, int size) {
    PageRequest pageRequest = PageRequest.of(page, size);
    String normalizedEmail = emptyToNull(email);
    Page<Invitation> resultPage = status == EInvitationStatus.EXPIRED
        ? invitationRepository.findAllExpiredForAdmin(normalizedEmail, LocalDateTime.now(), pageRequest)
        : status == EInvitationStatus.PENDING
            ? invitationRepository.findAllPendingForAdmin(normalizedEmail, LocalDateTime.now(), pageRequest)
            : invitationRepository.findAllWithFilters(status, normalizedEmail, pageRequest);

    List<InvitationResponse> data = resultPage.getContent()
        .stream()
        .map(invitationMapper::toInvitationResponse)
        .toList();

    return PageResponse.<InvitationResponse>builder()
        .currentPage(resultPage.getNumber())
        .totalPages(resultPage.getTotalPages())
        .pageSize(resultPage.getSize())
        .totalElements(resultPage.getTotalElements())
        .data(data)
        .build();
  }

  private void projectInvitation(Invitation invitation, String actor, String action, String previousStatus) {
    Map<String, Object> event = new HashMap<>();
    String eventId = "profile.invitation." + invitation.getId() + "." + action + "." + UUID.randomUUID();
    event.put("eventId", eventId);
    event.put("correlationId", eventId);
    event.put("source", "PROFILE"); event.put("actorId", actor); event.put("targetType", "INVITATION");
    event.put("targetId", invitation.getId()); event.put("action", action);
    event.put("before", previousStatus == null ? Map.of() : Map.of("status", previousStatus));
    event.put("after", Map.of("status", invitation.getStatus().name(), "role", invitation.getRole().name()));
    event.put("outcome", "SUCCESS"); event.put("occurredAt", Instant.now().toString());
    auditEventProjector.project(event);
  }

  private Invitation getInvitationByRawToken(String token) {
    String tokenHash = InvitationTokenUtils.sha256(token);
    return invitationRepository.findByTokenHash(tokenHash)
        .orElseThrow(() -> new AppException(ErrorCode.INVITATION_NOT_FOUND));
  }

  private void ensurePendingAndNotExpired(Invitation invitation) {
    if (invitation.getStatus() == EInvitationStatus.ACCEPTED) {
      throw new AppException(ErrorCode.INVITATION_ALREADY_ACCEPTED);
    }
    if (invitation.getStatus() == EInvitationStatus.REVOKED) {
      throw new AppException(ErrorCode.INVITATION_REVOKED);
    }
    if (invitation.getStatus() != EInvitationStatus.PENDING) {
      throw new AppException(ErrorCode.INVITATION_NOT_FOUND);
    }

    if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
      markExpired(invitation);
      throw new AppException(ErrorCode.INVITATION_EXPIRED);
    }
  }

  private void markExpired(Invitation invitation) {
    invitation.setStatus(EInvitationStatus.EXPIRED);
    invitationRepository.save(invitation);
  }

  private void validateInvitableRole(ERole role) {
    if (role != ERole.TEACHER && role != ERole.STUDENT) {
      throw new AppException(ErrorCode.INVITATION_INVALID_ROLE);
    }
  }

  private String provisionInvitedIdentity(String email, ERole role) {
    try {
      String token = tokenExchangeService.getAccessTokenForClient(TokenClientExchangeParamRequest.builder()
          .grant_type("client_credentials")
          .client_id(clientId)
          .client_secret(clientSecret)
          .build());

      RoleResponse roleResponse = identityClient.getRoleByName("Bearer " + token, role.name()).getBody();
      if (roleResponse == null) {
        throw new AppException(ErrorCode.INVITATION_INVALID_ROLE);
      }

      ResponseEntity<?> createResponse = tokenExchangeService.createUser(
          UserCreationParam.builder()
              .username(email)
              .email(email)
              .enabled(true)
              .emailVerified(true)
              .build());

      String userId = extractUserId(createResponse);

      identityClient.assignRoleForUser(
          "Bearer " + token,
          userId,
          List.of(new AssignRoleParam(roleResponse.getId(), roleResponse.getName())));

      return userId;
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private String ensureInvitedIdentity(Invitation invitation) {
    if (invitation.getInvitedUserId() != null && !invitation.getInvitedUserId().isBlank()) {
      return invitation.getInvitedUserId();
    }

    String invitedUserId = provisionInvitedIdentity(invitation.getEmail(), invitation.getRole());
    invitation.setInvitedUserId(invitedUserId);
    invitationRepository.save(invitation);
    return invitedUserId;
  }

  private void updateInvitedIdentityForPasswordAccept(
      String userId,
      AcceptInvitationRequest request,
      String email) {
    try {
      tokenExchangeService.updateUser(
          userId,
          UserCreationParam.builder()
              .username(request.getUsername())
              .firstName(request.getFirstName())
              .lastName(request.getLastName())
              .email(email)
              .enabled(true)
              .emailVerified(false)
              .build());
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void enableInvitedIdentity(String userId) {
    try {
      tokenExchangeService.enableUser(userId);
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void setPassword(String userId, String password) {
    try {
      String token = tokenExchangeService.getAccessTokenForClient(TokenClientExchangeParamRequest.builder()
          .grant_type("client_credentials")
          .client_id(clientId)
          .client_secret(clientSecret)
          .build());

      identityClient.resetPassword(
          "Bearer " + token,
          userId,
          Credential.builder()
              .type("password")
              .temporary(false)
              .value(password)
              .build());
    } catch (FeignException exception) {
      throw errorNormalizer.handleKeyCloakException(exception);
    }
  }

  private void createLocalUserIfAbsent(
      Invitation invitation,
      String firstName,
      String lastName,
      EGender gender,
      String preferredUsername,
      String email) {
    if (userRepository.findByUserId(invitation.getInvitedUserId()).isPresent()) {
      return;
    }

    String baseUsername = firstNonBlank(preferredUsername, extractEmailPrefix(invitation.getEmail()));
    String username = generateUniqueUsername(baseUsername);

    User user = User.builder()
        .userId(invitation.getInvitedUserId())
        .username(username)
        .email(email)
        .firstName(firstName)
        .lastName(lastName)
        .gender(gender)
        .status(EUserStatus.ACTIVE)
        .role(invitation.getRole())
        .joinAt(LocalDateTime.now())
        .build();

    userRepository.save(user);
  }

  private String generateUniqueUsername(String baseUsername) {
    String normalized = baseUsername == null || baseUsername.isBlank() ? "invited-user" : baseUsername;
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

  private String extractUserId(ResponseEntity<?> response) {
    String location = response.getHeaders().getFirst("Location");
    if (location == null || location.isBlank()) {
      throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION);
    }
    String[] split = location.split("/");
    return split[split.length - 1];
  }

  private String firstNonBlank(String first, String second) {
    if (first != null && !first.isBlank()) {
      return first;
    }
    if (second != null && !second.isBlank()) {
      return second;
    }
    return null;
  }

  private String extractEmailPrefix(String email) {
    int atIndex = email.indexOf('@');
    if (atIndex <= 0) {
      return email;
    }
    return email.substring(0, atIndex);
  }

  private String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
