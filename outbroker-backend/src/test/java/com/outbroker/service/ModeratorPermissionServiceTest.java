package com.outbroker.service;

import com.outbroker.common.ApiExceptions;
import com.outbroker.dto.ModeratorPermissionDtos;
import com.outbroker.entity.ModeratorModulePermission;
import com.outbroker.entity.ModeratorPermissionAuditLog;
import com.outbroker.entity.ModeratorPermissionRequest;
import com.outbroker.entity.PermissionModule;
import com.outbroker.entity.User;
import com.outbroker.repository.AdminActivityLogRepository;
import com.outbroker.repository.ModeratorModulePermissionRepository;
import com.outbroker.repository.ModeratorPermissionAuditLogRepository;
import com.outbroker.repository.ModeratorPermissionRequestRepository;
import com.outbroker.repository.PermissionModuleRepository;
import com.outbroker.repository.RefreshTokenRepository;
import com.outbroker.repository.UserRepository;
import com.outbroker.security.DynamicPermissionEvaluator;
import com.outbroker.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModeratorPermissionServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PermissionModuleRepository moduleRepository;
    @Mock private ModeratorModulePermissionRepository permissionRepository;
    @Mock private ModeratorPermissionRequestRepository requestRepository;
    @Mock private ModeratorPermissionAuditLogRepository permAuditRepository;
    @Mock private AdminActivityLogRepository adminActivityLogRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    private ModeratorPermissionService service;
    private DynamicPermissionEvaluator evaluator;

    private User adminUser;
    private User modUser;
    private PermissionModule verificationModule;
    private PermissionModule propertyModule;
    private PermissionModule userMgmtModule;

    @BeforeEach
    void setUp() {
        service = new ModeratorPermissionService(
                userRepository,
                moduleRepository,
                permissionRepository,
                requestRepository,
                permAuditRepository,
                adminActivityLogRepository,
                refreshTokenRepository,
                new BCryptPasswordEncoder()
        );
        evaluator = new DynamicPermissionEvaluator(service);

        adminUser = new User();
        adminUser.setId(1L);
        adminUser.setFullName("Chief Admin");
        adminUser.setEmail("admin@outbroker.in");
        adminUser.setRole("ADMIN");
        adminUser.setStatus("ACTIVE");

        modUser = new User();
        modUser.setId(20L);
        modUser.setFullName("Verification Mod");
        modUser.setEmail("mod@outbroker.in");
        modUser.setRole("MODERATOR");
        modUser.setStatus("ACTIVE");
        modUser.setPermissionVersion(1);

        verificationModule = new PermissionModule();
        verificationModule.setModuleKey("VERIFICATION_REVIEW");
        verificationModule.setDisplayName("Verification Review");
        verificationModule.setAllowModeratorGrant(true);
        verificationModule.setSupportsRead(true);
        verificationModule.setSupportsWrite(false);
        verificationModule.setSupportsCreate(false);
        verificationModule.setSupportsEdit(false);
        verificationModule.setSupportsModify(false);
        verificationModule.setSupportsDelete(false);
        verificationModule.setApprovalRestrictedToAdmin(true);

        propertyModule = new PermissionModule();
        propertyModule.setModuleKey("PROPERTY_LISTINGS");
        propertyModule.setDisplayName("Property Listings");
        propertyModule.setAllowModeratorGrant(true);
        propertyModule.setSupportsRead(true);
        propertyModule.setSupportsWrite(true);
        propertyModule.setSupportsCreate(false);
        propertyModule.setSupportsEdit(true);
        propertyModule.setSupportsModify(true);
        propertyModule.setSupportsDelete(true);
        propertyModule.setApprovalRestrictedToAdmin(true);

        userMgmtModule = new PermissionModule();
        userMgmtModule.setModuleKey("USER_MANAGEMENT");
        userMgmtModule.setDisplayName("User Management");
        userMgmtModule.setAllowModeratorGrant(false);
        userMgmtModule.setSupportsRead(false);
        userMgmtModule.setApprovalRestrictedToAdmin(true);
    }

    @Test
    void writePermissionNeverImpliesCreateEditModifyOrDelete() {
        ModeratorModulePermission perm = new ModeratorModulePermission();
        perm.setModeratorId(20L);
        perm.setModuleKey("PROPERTY_LISTINGS");
        perm.setCanRead(true);
        perm.setCanWrite(true);
        perm.setCanCreate(false);
        perm.setCanEdit(false);
        perm.setCanModify(false);
        perm.setCanDelete(false);
        perm.setActive(true);

        when(userRepository.findById(20L)).thenReturn(Optional.of(modUser));
        when(moduleRepository.findById("PROPERTY_LISTINGS")).thenReturn(Optional.of(propertyModule));
        when(permissionRepository.findByModeratorIdAndModuleKeyAndActiveTrue(20L, "PROPERTY_LISTINGS"))
                .thenReturn(Optional.of(perm));

        assertTrue(service.hasPermission(20L, "PROPERTY_LISTINGS", "READ"));
        assertTrue(service.hasPermission(20L, "PROPERTY_LISTINGS", "WRITE"));
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "CREATE"));
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "EDIT"));
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "MODIFY"));
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "DELETE"));
    }

    @Test
    void expiredTemporaryPermissionIsImmediatelyDenied() {
        ModeratorModulePermission expiredPerm = new ModeratorModulePermission();
        expiredPerm.setModeratorId(20L);
        expiredPerm.setModuleKey("PROPERTY_LISTINGS");
        expiredPerm.setCanRead(true);
        expiredPerm.setCanModify(true);
        expiredPerm.setActive(true);
        expiredPerm.setExpiresAt(Instant.now().minus(2, ChronoUnit.MINUTES));

        when(userRepository.findById(20L)).thenReturn(Optional.of(modUser));
        when(moduleRepository.findById("PROPERTY_LISTINGS")).thenReturn(Optional.of(propertyModule));
        when(permissionRepository.findByModeratorIdAndModuleKeyAndActiveTrue(20L, "PROPERTY_LISTINGS"))
                .thenReturn(Optional.of(expiredPerm));

        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "MODIFY"));
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "READ"));
    }

    @Test
    void adminOnlyModulesCanNeverBeGrantedToModerator() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(20L)).thenReturn(Optional.of(modUser));
        when(moduleRepository.findById("USER_MANAGEMENT")).thenReturn(Optional.of(userMgmtModule));

        ModeratorPermissionDtos.UpdateModulePermissionRequest req =
                new ModeratorPermissionDtos.UpdateModulePermissionRequest(
                        true, false, false, false, false, false, null, "Attempt delegate"
                );

        assertThrows(ApiExceptions.ForbiddenOperationException.class, () ->
                service.updateModulePermission(1L, 20L, "USER_MANAGEMENT", req)
        );
    }

    @Test
    void evaluatorAllowsAdminAndEnforcesLiveModeratorCheckAndDeniesCustomers() {
        JwtTokenProvider.AuthenticatedPrincipal adminPrincipal =
                new JwtTokenProvider.AuthenticatedPrincipal(1L, "admin@outbroker.in", "ADMIN", JwtTokenProvider.AUDIENCE_ADMIN);
        var adminAuth = new UsernamePasswordAuthenticationToken(
                adminPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        assertTrue(evaluator.can(adminAuth, "VERIFICATION_REVIEW", "READ"));

        JwtTokenProvider.AuthenticatedPrincipal ownerPrincipal =
                new JwtTokenProvider.AuthenticatedPrincipal(55L, "owner@outbroker.in", "OWNER", JwtTokenProvider.AUDIENCE_CUSTOMER);
        var ownerAuth = new UsernamePasswordAuthenticationToken(
                ownerPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))
        );
        assertFalse(evaluator.can(ownerAuth, "VERIFICATION_REVIEW", "READ"));
    }

    @Test
    void submittingPermissionRequestGrantsZeroImmediateAccessUntilAdminApproves() {
        ModeratorModulePermission readOnly = new ModeratorModulePermission();
        readOnly.setModeratorId(20L);
        readOnly.setModuleKey("PROPERTY_LISTINGS");
        readOnly.setCanRead(true);
        readOnly.setCanModify(false);
        readOnly.setActive(true);

        when(userRepository.findById(20L)).thenReturn(Optional.of(modUser));
        when(moduleRepository.findById("PROPERTY_LISTINGS")).thenReturn(Optional.of(propertyModule));
        when(permissionRepository.findByModeratorIdAndModuleKeyAndActiveTrue(20L, "PROPERTY_LISTINGS"))
                .thenReturn(Optional.of(readOnly));
        when(requestRepository.existsByModeratorIdAndModuleKeyAndRequestedOperationAndStatus(
                20L, "PROPERTY_LISTINGS", "MODIFY", ModeratorPermissionRequest.STATUS_PENDING))
                .thenReturn(false);
        when(requestRepository.saveAndFlush(any(ModeratorPermissionRequest.class))).thenAnswer(inv -> {
            ModeratorPermissionRequest r = inv.getArgument(0);
            r.setId(99L);
            return r;
        });
        when(permAuditRepository.save(any(ModeratorPermissionAuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        ModeratorPermissionDtos.PermissionRequestDto created = service.submitPermissionRequest(
                20L,
                new ModeratorPermissionDtos.SubmitPermissionRequest(
                        "PROPERTY_LISTINGS",
                        "MODIFY",
                        "Need temporary suspend access for weekend triage.",
                        12
                )
        );

        assertEquals(ModeratorPermissionRequest.STATUS_PENDING, created.status());
        assertFalse(readOnly.isCanModify());
        assertFalse(service.hasPermission(20L, "PROPERTY_LISTINGS", "MODIFY"));
    }
}
