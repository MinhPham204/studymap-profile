package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.Invitation;
import com.techmap.profileservice.enums.EInvitationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.time.LocalDateTime;

public interface InvitationRepository extends JpaRepository<Invitation, String> {
  Optional<Invitation> findByTokenHash(String tokenHash);

  List<Invitation> findByEmailAndStatus(String email, EInvitationStatus status);

  Optional<Invitation> findFirstByInvitedUserIdAndStatus(String invitedUserId, EInvitationStatus status);

  Optional<Invitation> findFirstByEmailIgnoreCaseAndStatus(String email, EInvitationStatus status);

  List<Invitation> findAllByEmailIgnoreCaseIn(Collection<String> emails);

  List<Invitation> findByStatus(EInvitationStatus status);

  @Query("""
      SELECT i FROM Invitation i
      WHERE (:status IS NULL OR i.status = :status)
        AND (CAST(:email AS string) IS NULL OR LOWER(i.email) LIKE LOWER(CONCAT('%', CAST(:email AS string), '%')))
      """)
  Page<Invitation> findAllWithFilters(@Param("status") EInvitationStatus status,
      @Param("email") String email,
      Pageable pageable);

  @Query("""
      SELECT i FROM Invitation i
      WHERE (i.status = com.techmap.profileservice.enums.EInvitationStatus.EXPIRED
          OR (i.status = com.techmap.profileservice.enums.EInvitationStatus.PENDING AND i.expiresAt <= :now))
        AND (CAST(:email AS string) IS NULL OR LOWER(i.email) LIKE LOWER(CONCAT('%', CAST(:email AS string), '%')))
      """)
  Page<Invitation> findAllExpiredForAdmin(@Param("email") String email, @Param("now") LocalDateTime now,
      Pageable pageable);

  @Query("""
      SELECT i FROM Invitation i
      WHERE i.status = com.techmap.profileservice.enums.EInvitationStatus.PENDING AND i.expiresAt > :now
        AND (CAST(:email AS string) IS NULL OR LOWER(i.email) LIKE LOWER(CONCAT('%', CAST(:email AS string), '%')))
      """)
  Page<Invitation> findAllPendingForAdmin(@Param("email") String email, @Param("now") LocalDateTime now,
      Pageable pageable);

  long countByStatus(EInvitationStatus status);

  long countByStatusAndExpiresAtBefore(EInvitationStatus status, LocalDateTime now);

  long countByStatusAndExpiresAtAfter(EInvitationStatus status, LocalDateTime now);
}
