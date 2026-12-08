package com.outbroker.repository;

import com.outbroker.entity.PermissionModule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PermissionModuleRepository extends JpaRepository<PermissionModule, String> {
    List<PermissionModule> findAllByOrderByAllowModeratorGrantDescModuleKeyAsc();
}
