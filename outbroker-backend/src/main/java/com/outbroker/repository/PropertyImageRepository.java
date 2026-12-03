package com.outbroker.repository;

import com.outbroker.entity.PropertyImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PropertyImageRepository extends JpaRepository<PropertyImage, Long> {
    List<PropertyImage> findByPropertyIdOrderBySortOrderAscIdAsc(Long propertyId);
    List<PropertyImage> findByPropertyIdIn(Collection<Long> propertyIds);
}
