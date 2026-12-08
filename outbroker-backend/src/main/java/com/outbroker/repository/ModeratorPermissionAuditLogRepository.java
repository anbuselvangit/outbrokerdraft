package com.outbroker.repository;

import com.outbroker.entity.ModeratorPermissionAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ModeratorPermissionAuditLogRepository extends JpaRepository<ModeratorPermissionAuditLog, Long> {
    List<ModeratorPermissionAuditLog> findByModeratorUserIdOrderByCreatedAtDesc(Long moderatorUserId);
    List<ModeratorPermissionAuditLog> findTop100ByOrderByCreatedAtDesc();
}
