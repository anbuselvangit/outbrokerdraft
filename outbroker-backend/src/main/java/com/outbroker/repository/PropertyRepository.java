package com.outbroker.repository;

import com.outbroker.entity.Property;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PropertyRepository extends JpaRepository<Property, Long>, JpaSpecificationExecutor<Property> {
    long countByStatus(String status);
    long countByStatusNot(String status);
    long countByStatusIn(Collection<String> statuses);
    long countByAssignedAdminIdAndStatusIn(Long adminId, Collection<String> statuses);
    List<Property> findByOwnerIdAndStatusNotOrderBySubmittedAtDesc(Long ownerId, String excludedStatus);
    List<Property> findByOwnerIdOrderBySubmittedAtDesc(Long ownerId);
    Optional<Property> findByOwnerIdAndClientSubmissionId(Long ownerId, String clientSubmissionId);
    Page<Property> findByStatusOrderByApprovedAtDesc(String status, Pageable pageable);
}
