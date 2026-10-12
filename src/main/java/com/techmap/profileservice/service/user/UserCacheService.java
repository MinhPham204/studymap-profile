package com.techmap.profileservice.service.user;

import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.exception.AppException;
import com.techmap.profileservice.exception.ErrorCode;
import com.techmap.profileservice.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserCacheService {

  UserRepository userRepository;

  @Cacheable(value = "user_data", key = "#userId")
  public User getUserById(String userId) {
    return userRepository.findByUserId(userId)
        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
  }

  @CacheEvict(value = "user_data", key = "#userId")
  public void evictUserCache(String userId) {
    log.debug("Evicting user cache for userId: {}", userId);
  }
}
