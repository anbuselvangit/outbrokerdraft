package com.outbroker.repository;

import com.outbroker.entity.GpsVerificationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GpsVerificationLogRepository extends JpaRepository<GpsVerificationLog, Long> {
    List<GpsVerificationLog> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
    long countByResult(String result);
}
