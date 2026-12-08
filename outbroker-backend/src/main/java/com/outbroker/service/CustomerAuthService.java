package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.AuthDtos;
import com.outbroker.entity.RefreshToken;
import com.outbroker.entity.User;
import com.outbroker.entity.UserRole;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Customer authentication service for the OUTBROKER Android App
 * (TENANT, BUYER, OWNER, SELLER, BROKER).
 * Explicitly blocks ADMIN accounts so Admin authentication stays strictly isolated.
 */
@Service
public class CustomerAuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public CustomerAuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public AuthDtos.AuthTokenResponse register(AuthDtos.RegisterRequest req) {
        UserRole parsedRole = UserRole.parse(req.role())
                .filter(UserRole::isCustomerRole)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException(
                        "Customer registration supports TENANT, BUYER, OWNER, SELLER, or BROKER only."
                ));
        String role = parsedRole.name();
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String phone = req.phone().trim();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiExceptions.ConflictException("Email address is already registered.");
        }
        if (userRepository.existsByPhone(phone)) {
            throw new ApiExceptions.ConflictException("Phone number is already registered.");
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setCity(req.city() == null || req.city().isBlank() ? "Bengaluru" : req.city().trim());
        user.setPhoneVerified(true);

        return issueCustomerTokens(userRepository.save(user));
    }

    @Transactional
    public AuthDtos.AuthTokenResponse login(AuthDtos.LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> new ApiExceptions.BadRequestException("Invalid email or password."));
        if ("ADMIN".equalsIgnoreCase(user.getRole()) || "MODERATOR".equalsIgnoreCase(user.getRole())) {
            throw new ApiExceptions.ForbiddenOperationException(
                    "Administrator and moderator accounts must sign in on the OUTBROKER Admin Web Dashboard."
            );
        }
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiExceptions.BadRequestException("Invalid email or password.");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new ApiExceptions.ForbiddenOperationException("Account has been suspended.");
        }
        return issueCustomerTokens(user);
    }

    @Transactional
    public AuthDtos.AuthTokenResponse refresh(AuthDtos.RefreshTokenRequest req) {
        Claims claims;
        try {
            claims = jwtTokenProvider.parseAndValidate(req.refreshToken().trim());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiExceptions.ForbiddenOperationException("Invalid or expired refresh token.");
        }
        if (!"REFRESH".equals(claims.get("type", String.class))
                || !JwtTokenProvider.AUDIENCE_CUSTOMER.equals(claims.get("aud", String.class))) {
            throw new ApiExceptions.ForbiddenOperationException("Refresh token is not valid for the customer app.");
        }

        String hash = JwtTokenProvider.sha256Hex(req.refreshToken().trim());
        RefreshToken token = refreshTokenRepository.findByTokenHashAndRevokedFalse(hash)
                .orElseThrow(() -> new ApiExceptions.ForbiddenOperationException("Refresh token revoked."));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw new ApiExceptions.ForbiddenOperationException("Refresh token expired.");
        }

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User not found."));
        if ("ADMIN".equalsIgnoreCase(user.getRole())
                || "MODERATOR".equalsIgnoreCase(user.getRole())
                || !"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw new ApiExceptions.ForbiddenOperationException("Customer session is no longer active.");
        }

        token.setRevoked(true);
        refreshTokenRepository.save(token);
        return issueCustomerTokens(user);
    }

    @Transactional
    public void logout(Long userId) {
        refreshTokenRepository.revokeAllActiveForUser(userId);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("User not found."));
        return toProfile(user);
    }

    private AuthDtos.AuthTokenResponse issueCustomerTokens(User user) {
        String sessionJti = java.util.UUID.randomUUID().toString();
        String access = jwtTokenProvider.generateAccessToken(
                user.getId(), user.getEmail(), user.getRole(), JwtTokenProvider.AUDIENCE_CUSTOMER, sessionJti
        );
        String refresh = jwtTokenProvider.generateRefreshToken(user.getId(), JwtTokenProvider.AUDIENCE_CUSTOMER);

        RefreshToken entity = new RefreshToken();
        entity.setUserId(user.getId());
        entity.setTokenHash(JwtTokenProvider.sha256Hex(refresh));
        entity.setSessionJti(sessionJti);
        entity.setExpiresAt(Instant.now().plusMillis(jwtTokenProvider.getRefreshExpirationMs()));
        entity.setRevoked(false);
        refreshTokenRepository.save(entity);

        return new AuthDtos.AuthTokenResponse(access, refresh, "Bearer", toProfile(user));
    }

    private AuthDtos.UserProfileResponse toProfile(User u) {
        return new AuthDtos.UserProfileResponse(
                u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(),
                u.getStatus(), u.getCity(), u.isEmailVerified(), u.isPhoneVerified(), u.getCreatedAt()
        );
    }
}
