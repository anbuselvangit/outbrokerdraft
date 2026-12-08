package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Append-only-safe account erasure service.
 *
 * Because gps_verification_logs, verification_audit_history, verification_submissions, and
 * property_location_history are protected by ON DELETE RESTRICT foreign keys and PostgreSQL
 * BEFORE UPDATE OR DELETE immutability triggers, user accounts are NEVER hard-deleted.
 * Instead, PII is scrubbed in place on the users row and all sessions are revoked.
 */
@Service
public class AccountErasureService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountErasureService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User softDeleteAndAnonymizeAccount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User account not found."));
        if ("ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException("The single designated administrator account cannot be self-deleted.");
        }
        if ("DELETED".equalsIgnoreCase(user.getStatus())) {
            return user;
        }

        Instant now = Instant.now();
        user.setStatus("DELETED");
        user.setDeletedAt(now);
        user.setFullName("Deleted User");
        user.setEmail("deleted_" + user.getId() + "@anonymized.local");
        user.setPhone("DEL-" + user.getId() + "-" + UUID.randomUUID().toString().substring(0, 6));
        user.setPasswordHash(passwordEncoder.encode("DELETED-" + UUID.randomUUID()));
        user.setEmailVerified(false);
        user.setPhoneVerified(false);
        User saved = userRepository.saveAndFlush(user);

        List<RefreshToken> activeTokens = refreshTokenRepository.findByUserIdAndRevokedFalse(user.getId());
        for (RefreshToken token : activeTokens) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        }

        return saved;
    }
}
