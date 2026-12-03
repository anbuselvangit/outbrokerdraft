package com.outbroker.repository;

import com.outbroker.entity.PropertyDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PropertyDocumentRepository extends JpaRepository<PropertyDocument, Long> {
    List<PropertyDocument> findByPropertyIdOrderByUploadedAtDesc(Long propertyId);
    List<PropertyDocument> findByPropertyIdIn(Collection<Long> propertyIds);
    long countByVerificationStatusIn(Collection<String> statuses);
}
