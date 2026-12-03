package com.outbroker.repository;

import com.outbroker.entity.PropertyApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PropertyApprovalHistoryRepository extends JpaRepository<PropertyApprovalHistory, Long> {
    List<PropertyApprovalHistory> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
}
