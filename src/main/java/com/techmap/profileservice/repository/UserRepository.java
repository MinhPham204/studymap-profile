package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.ERole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByUserId(String userId);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsername(String username);

    List<User> findAllByUserIdIn(List<String> userIds);

    Page<User> findByEmailContainingIgnoreCase(String email, Pageable pageable);

    Page<User> findByEmailContainingIgnoreCaseAndRole(String email, ERole role, Pageable pageable);
}
