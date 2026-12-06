package com.outbroker.repository;

import com.outbroker.entity.PropertyReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PropertyReportRepository extends JpaRepository<PropertyReport, Long> {
    Page<PropertyReport> findByStatusIgnoreCaseOrderByCreatedAtDesc(String status, Pageable pageable);
    Page<PropertyReport> findAllByOrderByCreatedAtDesc(Pageable pageable);
    long countByStatusIgnoreCase(String status);
}
