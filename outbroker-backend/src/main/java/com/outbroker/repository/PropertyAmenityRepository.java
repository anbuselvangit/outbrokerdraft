package com.outbroker.repository;

import com.outbroker.entity.PropertyAmenity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PropertyAmenityRepository extends JpaRepository<PropertyAmenity, Long> {
    List<PropertyAmenity> findByPropertyId(Long propertyId);
    void deleteByPropertyId(Long propertyId);
}
