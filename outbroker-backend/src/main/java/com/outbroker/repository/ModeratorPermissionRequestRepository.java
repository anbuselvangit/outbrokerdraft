package com.outbroker.repository;

import com.outbroker.entity.ModeratorPermissionRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface ModeratorPermissionRequestRepository extends JpaRepository<ModeratorPermissionRequest, Long> {
    List<ModeratorPermissionRequest> findByModeratorUserIdOrderByCreatedAtDesc(Long moderatorUserId);
    List<ModeratorPermissionRequest> findByStatusOrderByCreatedAtAsc(String status);
    List<ModeratorPermissionRequest> findAllByOrderByCreatedAtDesc();
    List<ModeratorPermissionRequest> findByModeratorUserIdAndModuleKeyAndStatus(
            Long moderatorUserId, String moduleKey, String status
    );
    List<ModeratorPermissionRequest> findByStatusAndGrantedExpiresAtNotNullAndGrantedExpiresAtLessThanEqual(
            String status, Instant now
    );
}
