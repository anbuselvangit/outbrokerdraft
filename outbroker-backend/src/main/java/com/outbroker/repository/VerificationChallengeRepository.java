package com.outbroker.repository;

import com.outbroker.entity.VerificationChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface VerificationChallengeRepository extends JpaRepository<VerificationChallenge, Long> {

    Optional<VerificationChallenge> findByNonce(String nonce);

    long countByUserIdAndPropertyIdAndCreatedAtAfter(Long userId, Long propertyId, Instant since);

    long countByUserIdAndCreatedAtAfter(Long userId, Instant since);

    @Modifying
    @Query("""
            UPDATE VerificationChallenge c
               SET c.invalidatedAt = :now
             WHERE c.userId = :userId
               AND c.propertyId = :propertyId
               AND c.usedAt IS NULL
               AND c.invalidatedAt IS NULL
            """)
    int invalidateOpenChallengesForProperty(
            @Param("userId") Long userId,
            @Param("propertyId") Long propertyId,
            @Param("now") Instant now
    );
}
