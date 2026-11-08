package com.techmap.profileservice.repository;

import com.techmap.profileservice.entity.AdminAccountAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAccountAuditRepository extends JpaRepository<AdminAccountAudit, String> {
    Page<AdminAccountAudit> findByTargetUserIdOrderByCreatedAtDesc(String targetUserId, Pageable pageable);
}
