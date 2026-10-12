package com.techmap.profileservice.grpc.server;

import com.memap.grpc.profile.*;
import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.repository.UserRepository;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * gRPC service for user profile lookups.
 * Provides lightweight endpoints for fetching user profiles by ID.
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class ProfileGrpcService extends ProfileLookupServiceGrpc.ProfileLookupServiceImplBase {

  private final UserRepository userRepository;

  /**
   * Get user profile by userId (single lookup).
   *
   * @param request          the request containing user_id
   * @param responseObserver the response observer
   */
  @Override
  public void getUserProfile(com.memap.grpc.profile.GetUserProfileRequest request,
      StreamObserver<UserProfileResponse> responseObserver) {
    String userId = request.getUserId();
    log.debug("gRPC getUserProfile called for userId: {}", userId);

    try {
      UserProfileResponse.Builder responseBuilder = UserProfileResponse.newBuilder()
          .setUserId(userId);

      if (userId == null || userId.isBlank()) {
        responseBuilder.setFound(false)
            .setDisplayName("")
            .setEmail("")
            .setAvatarUrl("")
            .setRole("");
      } else {
        userRepository.findByUserId(userId)
            .ifPresentOrElse(
                user -> responseBuilder
                    .setFound(true)
                    .setDisplayName(buildDisplayName(user))
                    .setEmail(user.getEmail() != null ? user.getEmail() : "")
                    .setAvatarUrl(user.getAvatar() != null ? user.getAvatar() : "")
                    .setRole(user.getRole() != null ? user.getRole().name() : ""),
                () -> responseBuilder
                    .setFound(false)
                    .setDisplayName("")
                    .setEmail("")
                    .setAvatarUrl("")
                    .setRole(""));
      }

      responseObserver.onNext(responseBuilder.build());
      responseObserver.onCompleted();
    } catch (Exception e) {
      log.error("Error fetching user profile for userId {}: {}", userId, e.getMessage(), e);
      // Return graceful response instead of error
      responseObserver.onNext(UserProfileResponse.newBuilder()
          .setUserId(userId)
          .setFound(false)
          .setDisplayName("")
          .setEmail("")
          .setAvatarUrl("")
          .setRole("")
          .build());
      responseObserver.onCompleted();
    }
  }

  /**
   * Get multiple user profiles by userIds (batch lookup).
   *
   * @param request          the request containing list of user_ids
   * @param responseObserver the response observer
   */
  @Override
  public void getUserProfiles(GetUserProfilesRequest request, StreamObserver<UserProfilesResponse> responseObserver) {
    List<String> userIds = request.getUserIdsList();
    log.debug("gRPC getUserProfiles called for {} userIds", userIds.size());

    try {
      UserProfilesResponse.Builder responseBuilder = UserProfilesResponse.newBuilder();

      if (userIds != null && !userIds.isEmpty()) {
        // Filter out null/blank ids
        List<String> validIds = userIds.stream()
            .filter(id -> id != null && !id.isBlank())
            .distinct()
            .collect(Collectors.toList());

        if (!validIds.isEmpty()) {
          // Batch fetch from database
          List<User> users = userRepository.findAllByUserIdIn(validIds);

          // Build map of userId -> profile data
          Map<String, UserProfileData> profileMap = users.stream()
              .collect(Collectors.toMap(
                  User::getUserId,
                  user -> UserProfileData.newBuilder()
                      .setDisplayName(buildDisplayName(user))
                      .setEmail(user.getEmail() != null ? user.getEmail() : "")
                      .setAvatarUrl(user.getAvatar() != null ? user.getAvatar() : "")
                      .setRole(user.getRole() != null ? user.getRole().name() : "")
                      .build(),
                  (existing, replacement) -> existing // Handle duplicates by keeping first
              ));

          responseBuilder.putAllProfiles(profileMap);
        }
      }

      responseObserver.onNext(responseBuilder.build());
      responseObserver.onCompleted();
    } catch (Exception e) {
      log.error("Error fetching user profiles for {} userIds: {}", userIds.size(), e.getMessage(), e);
      // Return empty map instead of error
      responseObserver.onNext(UserProfilesResponse.newBuilder().build());
      responseObserver.onCompleted();
    }
  }

  /**
   * Get user profile by email (single lookup).
   *
   * @param request          the request containing email
   * @param responseObserver the response observer
   */
  @Override
  public void getUserByEmail(GetUserByEmailRequest request, StreamObserver<UserProfileResponse> responseObserver) {
    String email = request.getEmail();
    log.debug("gRPC getUserByEmail called for email: {}", email);

    try {
      UserProfileResponse.Builder responseBuilder = UserProfileResponse.newBuilder()
          .setEmail(email);

      if (email == null || email.isBlank()) {
        responseBuilder.setFound(false)
            .setUserId("")
            .setDisplayName("")
            .setAvatarUrl("")
            .setRole("");
      } else {
        userRepository.findByEmailIgnoreCase(email)
            .ifPresentOrElse(
                user -> responseBuilder
                    .setFound(true)
                    .setUserId(user.getUserId())
                    .setDisplayName(buildDisplayName(user))
                    .setAvatarUrl(user.getAvatar() != null ? user.getAvatar() : "")
                    .setRole(user.getRole() != null ? user.getRole().name() : ""),
                () -> responseBuilder
                    .setFound(false)
                    .setUserId("")
                    .setDisplayName("")
                    .setAvatarUrl("")
                    .setRole(""));
      }

      responseObserver.onNext(responseBuilder.build());
      responseObserver.onCompleted();
    } catch (Exception e) {
      log.error("Error fetching user profile for email {}: {}", email, e.getMessage(), e);
      // Return graceful response instead of error
      responseObserver.onNext(UserProfileResponse.newBuilder()
          .setEmail(email)
          .setFound(false)
          .setUserId("")
          .setDisplayName("")
          .setAvatarUrl("")
          .setRole("")
          .build());
      responseObserver.onCompleted();
    }
  }

  /**
   * Build display name from user's firstName and lastName.
   * Falls back to username if names are not available.
   *
   * @param user the user entity
   * @return the display name
   */
  private String buildDisplayName(User user) {
    String firstName = user.getFirstName();
    String lastName = user.getLastName();

    if ((firstName == null || firstName.isBlank()) && (lastName == null || lastName.isBlank())) {
      // Fall back to username
      return user.getUsername() != null ? user.getUsername() : "";
    }

    StringBuilder displayName = new StringBuilder();
    if (firstName != null && !firstName.isBlank()) {
      displayName.append(firstName);
    }
    if (lastName != null && !lastName.isBlank()) {
      if (displayName.length() > 0) {
        displayName.append(" ");
      }
      displayName.append(lastName);
    }
    return displayName.toString();
  }
}
