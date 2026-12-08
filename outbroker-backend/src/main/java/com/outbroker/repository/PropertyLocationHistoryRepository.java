package com.outbroker.repository;

import com.outbroker.entity.PropertyLocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PropertyLocationHistoryRepository extends JpaRepository<PropertyLocationHistory, Long> {
    List<PropertyLocationHistory> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
}
