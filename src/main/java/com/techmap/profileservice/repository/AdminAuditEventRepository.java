package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.AdminAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface AdminAuditEventRepository extends JpaRepository<AdminAuditEvent, String>,
        JpaSpecificationExecutor<AdminAuditEvent> {
    @Modifying
    @Query(value = "INSERT INTO public.admin_audit_events (id,event_id,source,actor_id,target_type,target_id,action,before_json,after_json,outcome,error_code,correlation_id,occurred_at,projected_at) "
            + "VALUES (:id,:eventId,:source,:actorId,:targetType,:targetId,:action,:beforeJson,:afterJson,:outcome,:errorCode,:correlationId,:occurredAt,:projectedAt) "
            + "ON CONFLICT (event_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") String id, @Param("eventId") String eventId, @Param("source") String source,
                       @Param("actorId") String actorId, @Param("targetType") String targetType,
                       @Param("targetId") String targetId, @Param("action") String action,
                       @Param("beforeJson") String beforeJson, @Param("afterJson") String afterJson,
                       @Param("outcome") String outcome, @Param("errorCode") String errorCode,
                       @Param("correlationId") String correlationId, @Param("occurredAt") Instant occurredAt,
                       @Param("projectedAt") Instant projectedAt);
}
