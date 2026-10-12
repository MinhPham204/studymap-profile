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
import java.util.Optional;

public interface InvitationRepository extends JpaRepository<Invitation, String> {
  Optional<Invitation> findByTokenHash(String tokenHash);

  List<Invitation> findByEmailAndStatus(String email, EInvitationStatus status);

  Optional<Invitation> findFirstByInvitedUserIdAndStatus(String invitedUserId, EInvitationStatus status);

  Optional<Invitation> findFirstByEmailIgnoreCaseAndStatus(String email, EInvitationStatus status);

  List<Invitation> findByStatus(EInvitationStatus status);

  @Query("""
      SELECT i FROM Invitation i
      WHERE (:status IS NULL OR i.status = :status)
        AND (:email IS NULL OR LOWER(i.email) LIKE LOWER(CONCAT('%', :email, '%')))
      """)
  Page<Invitation> findAllWithFilters(@Param("status") EInvitationStatus status,
      @Param("email") String email,
      Pageable pageable);
}
