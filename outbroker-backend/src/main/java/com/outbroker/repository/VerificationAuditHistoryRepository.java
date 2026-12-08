package com.outbroker.repository;

import com.outbroker.entity.VerificationAuditHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VerificationAuditHistoryRepository extends JpaRepository<VerificationAuditHistory, Long> {
    List<VerificationAuditHistory> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);
    List<VerificationAuditHistory> findBySubmissionIdOrderByCreatedAtDesc(Long submissionId);
}
