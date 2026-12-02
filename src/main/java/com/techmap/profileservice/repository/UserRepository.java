package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.User;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface UserRepository extends JpaRepository<User, String>, JpaSpecificationExecutor<User> {
    Optional<User> findByUserId(String userId);

    Optional<User> findByEmailIgnoreCase(String email);

    List<User> findAllByEmailIgnoreCaseIn(Collection<String> emails);

    boolean existsByUsername(String username);

    List<User> findAllByUserIdIn(List<String> userIds);

    Page<User> findByEmailContainingIgnoreCase(String email, Pageable pageable);

    Page<User> findByEmailContainingIgnoreCaseAndRole(String email, ERole role, Pageable pageable);

    long countByRoleAndStatus(ERole role, EUserStatus status);

    long countByStatus(EUserStatus status);
}
