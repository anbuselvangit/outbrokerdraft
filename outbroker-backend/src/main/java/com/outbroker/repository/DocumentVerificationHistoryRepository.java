package com.outbroker.repository;

import com.outbroker.entity.DocumentVerificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentVerificationHistoryRepository extends JpaRepository<DocumentVerificationHistory, Long> {
    List<DocumentVerificationHistory> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
    List<DocumentVerificationHistory> findByDocumentIdOrderByCreatedAtDesc(Long documentId);
}
