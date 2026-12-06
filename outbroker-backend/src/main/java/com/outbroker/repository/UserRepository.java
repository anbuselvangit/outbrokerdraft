package com.outbroker.repository;

import com.outbroker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, Long id);
    boolean existsByRoleIgnoreCase(String role);
    Optional<User> findFirstByRoleIgnoreCase(String role);
    List<User> findAllByRoleIgnoreCase(String role);
    long countByRoleIgnoreCase(String role);
    long countByStatusIgnoreCase(String status);
}
