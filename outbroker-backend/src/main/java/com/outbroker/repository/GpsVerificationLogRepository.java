package com.outbroker.repository;

import com.outbroker.entity.GpsVerificationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GpsVerificationLogRepository extends JpaRepository<GpsVerificationLog, Long> {
    List<GpsVerificationLog> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
    Optional<GpsVerificationLog> findTopByUserIdAndCapturedLatIsNotNullAndCapturedLngIsNotNullOrderByCreatedAtDesc(Long userId);
    long countByResult(String result);
}
