package com.outbroker.repository;

import com.outbroker.entity.AdminActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface AdminActivityLogRepository
        extends JpaRepository<AdminActivityLog, Long>, JpaSpecificationExecutor<AdminActivityLog> {
    List<AdminActivityLog> findTop100ByOrderByCreatedAtDesc();
}
