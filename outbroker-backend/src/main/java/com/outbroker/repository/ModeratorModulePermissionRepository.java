package com.outbroker.repository;

import com.outbroker.entity.ModeratorModulePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ModeratorModulePermissionRepository extends JpaRepository<ModeratorModulePermission, Long> {
    Optional<ModeratorModulePermission> findByModeratorUserIdAndModuleKey(Long moderatorUserId, String moduleKey);
    List<ModeratorModulePermission> findByModeratorUserIdOrderByModuleKeyAsc(Long moderatorUserId);
    List<ModeratorModulePermission> findByModeratorUserIdAndActiveTrueOrderByModuleKeyAsc(Long moderatorUserId);
    List<ModeratorModulePermission> findByActiveTrueAndExpiresAtNotNullAndExpiresAtLessThanEqual(Instant now);
}
