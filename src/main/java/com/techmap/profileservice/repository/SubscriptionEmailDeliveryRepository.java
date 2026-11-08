package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.SubscriptionEmailDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SubscriptionEmailDeliveryRepository extends JpaRepository<SubscriptionEmailDelivery, String> {
    long countByLastErrorIsNotNull();

    Page<SubscriptionEmailDelivery> findByLastErrorIsNotNullOrderByNextAttemptAtDesc(Pageable pageable);

    @Modifying
    @Transactional
    @Query("update SubscriptionEmailDelivery d set d.status = 'SENDING', d.claimedAt = :now, "
            + "d.attemptCount = d.attemptCount + 1, d.version = d.version + 1 "
            + "where d.eventId = :eventId and ((d.status = 'PENDING' and d.nextAttemptAt <= :now) "
            + "or (d.status = 'SENDING' and d.claimedAt <= :staleBefore))")
    int claimForDelivery(@Param("eventId") String eventId, @Param("now") Instant now,
                         @Param("staleBefore") Instant staleBefore);

    List<SubscriptionEmailDelivery> findTop100ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            String status, Instant now);
    List<SubscriptionEmailDelivery> findTop100ByStatusAndClaimedAtLessThanEqualOrderByClaimedAtAsc(
            String status, Instant staleBefore);
}
