package com.outbroker.repository;

import com.outbroker.entity.VerificationSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VerificationSubmissionRepository extends JpaRepository<VerificationSubmission, Long> {

    boolean existsBySha256(String sha256);

    boolean existsByNonce(String nonce);

    boolean existsByPropertyIdAndStatus(Long propertyId, String status);

    Optional<VerificationSubmission> findTopByPropertyIdOrderByCreatedAtDesc(Long propertyId);

    List<VerificationSubmission> findByPropertyIdOrderByCreatedAtDesc(Long propertyId);

    List<VerificationSubmission> findByStatusOrderByCreatedAtAsc(String status);

    List<VerificationSubmission> findAllByOrderByCreatedAtDesc();

    List<VerificationSubmission> findByUserIdOrderByCreatedAtDesc(Long userId);
}
