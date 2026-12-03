package com.outbroker;

import com.outbroker.common.ApiExceptions;
import com.outbroker.common.ApiResponse;
import com.outbroker.common.GlobalExceptionHandler;
import com.outbroker.dto.AdminAuthDtos;
import com.outbroker.dto.PropertyDtos;
import com.outbroker.entity.Property;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.PropertyAmenityRepository;
import com.outbroker.repository.PropertyApprovalHistoryRepository;
import com.outbroker.repository.PropertyRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.JwtTokenProvider;
import com.outbroker.service.AdminAuthService;
import com.outbroker.service.CustomerPropertyService;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminSecurityAndApprovalTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private AdminActivityLogRepository auditLogRepository;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private PropertyRepository propertyRepository;
    @Mock private PropertyAmenityRepository amenityRepository;
    @Mock private PropertyApprovalHistoryRepository approvalHistoryRepository;

    @Test
    void globalExceptionHandlerMapsAccessDeniedTo403Not500() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ApiResponse<Void>> forbidden =
                handler.handleSecurityAccessDenied(new AccessDeniedException("Denied"));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());

        ResponseEntity<ApiResponse<Void>> conflict =
                handler.handleConflict(new OptimisticLockException("Stale version"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());

        ResponseEntity<ApiResponse<Void>> rateLimited =
                handler.handleRateLimited(new ApiExceptions.TooManyRequestsException("Too many attempts"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, rateLimited.getStatusCode());
    }

    @Test
    void c1PublicAdminSetupDisabledByDefaultWhenSetupSecretUnset() {
        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                "",
                "",
                "Admin",
                "+910000000001",
                ""
        );

        assertFalse(service.isSecretProtectedSetupEnabled());
        AdminAuthDtos.InitialAdminSetupRequest req = new AdminAuthDtos.InitialAdminSetupRequest(
                "Attacker", "attacker@example.com", "+919999999999", "StrongPass#2026"
        );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.claimInitialAdmin(req, null)
        );
    }

    @Test
    void c1AdminSetupLockedPermanentlyWhenAdminAlreadyExists() {
        when(userRepository.existsByRoleIgnoreCase("ADMIN")).thenReturn(true);

        AdminAuthService service = new AdminAuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                new BCryptPasswordEncoder(),
                jwtTokenProvider,
                "",
                "",
                "Admin",
                "+910000000001",
                "ValidDeploymentSetupSecret2026!"
        );

        AdminAuthDtos.InitialAdminSetupRequest req = new AdminAuthDtos.InitialAdminSetupRequest(
                "Second Admin", "second@outbroker.in", "+919999999998", "StrongPass#2026"
        );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.claimInitialAdmin(req, "ValidDeploymentSetupSecret2026!")
        );
    }

    @Test
    void c2CustomerPropertySubmissionAlwaysForcesPendingApproval() {
        User owner = new User();
        owner.setFullName("Rohan Owner");
        owner.setEmail("owner@outbroker.in");
        owner.setRole("OWNER");
        owner.setStatus("ACTIVE");

        when(userRepository.findById(42L)).thenReturn(Optional.of(owner));
        when(propertyRepository.saveAndFlush(any(Property.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerPropertyService service = new CustomerPropertyService(
                propertyRepository,
                amenityRepository,
                approvalHistoryRepository,
                userRepository
        );

        PropertyDtos.CreatePropertyRequest req = new PropertyDtos.CreatePropertyRequest(
                "Koramangala 2BHK",
                "Direct owner apartment",
                "RENT",
                "APARTMENT",
                40000L,
                150000L,
                2,
                2,
                1150,
                "SEMI_FURNISHED",
                "Bengaluru",
                "Karnataka",
                "Koramangala",
                "80 Feet Road",
                12.9352,
                77.6245,
                List.of("Lift", "Security")
        );

        PropertyDtos.PropertySummaryDto result = service.submitProperty(42L, req);
        assertEquals("PENDING_APPROVAL", result.status());
        assertFalse(result.verifiedBadge());
    }
}
