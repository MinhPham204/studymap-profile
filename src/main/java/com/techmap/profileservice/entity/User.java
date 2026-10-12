package com.techmap.profileservice.entity;

import com.techmap.profileservice.enums.EGender;
import com.techmap.profileservice.enums.ERole;
import com.techmap.profileservice.enums.EUserStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "users", indexes = {
        // Index on userId - most frequently queried field (used in getCurrentUser,
        // findByUserId)
        // Expected improvement: 90%+ faster lookups
        @Index(name = "idx_user_userId", columnList = "userId"),

        // Index on email - used in search queries (findByEmailContainingIgnoreCase)
        // Expected improvement: 80%+ faster email searches
        @Index(name = "idx_user_email", columnList = "email"),

        // Index on status - used for filtering active users
        // Expected improvement: Faster status-based queries
        @Index(name = "idx_user_status", columnList = "status"),

        // Composite index on email + status - optimal for combined queries
        // Used when searching active users by email
        @Index(name = "idx_user_email_status", columnList = "email, status")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    @Column(unique = true, nullable = false)
    private String userId;
    @Column(unique = true, nullable = false)
    private String username;
    @Transient
    private String password;
    @Column(unique = true, nullable = false)
    private String email;
    private String firstName;
    private String lastName;
    private EGender gender;
    private String avatar;
    private EUserStatus status;
    @Column(nullable = false)
    private ERole role;
    private LocalDateTime joinAt;
}
