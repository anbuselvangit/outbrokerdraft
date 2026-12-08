package com.outbroker.security;

import com.outbroker.service.ModeratorPermissionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Spring Security SpEL permission evaluator (@PreAuthorize("@perm.can(authentication, 'MODULE', 'OP')")).
 *
 * Security invariants:
 *  - ROLE_ADMIN always passes.
 *  - ADMIN-only governance modules and APPROVE/REJECT actions ALWAYS return false for non-ADMIN callers.
 *  - ROLE_MODERATOR is evaluated live against PostgreSQL on every request (never trusting JWT claims).
 *  - Fails closed on any lookup failure or unexpected exception.
 */
@Component("perm")
public class DynamicPermissionEvaluator {

    private static final Logger log = LoggerFactory.getLogger(DynamicPermissionEvaluator.class);

    private final ModeratorPermissionService permissionService;

    public DynamicPermissionEvaluator(ModeratorPermissionService permissionService) {
        this.permissionService = permissionService;
    }

    public boolean can(Authentication authentication, String moduleKey, String operation) {
        if (authentication == null || !authentication.isAuthenticated() || moduleKey == null || operation == null) {
            return false;
        }
        try {
            boolean isAdmin = hasAuthority(authentication, "ROLE_ADMIN");
            if (isAdmin) {
                return true;
            }
            if (!hasAuthority(authentication, "ROLE_MODERATOR")) {
                return false;
            }

            String cleanModule = moduleKey.trim().toUpperCase(Locale.ROOT);
            String cleanOp = operation.trim().toUpperCase(Locale.ROOT);
            if (ModeratorPermissionService.ADMIN_ONLY_MODULES.contains(cleanModule)
                    || !ModeratorPermissionService.VALID_OPERATIONS.contains(cleanOp)) {
                return false;
            }

            Object principal = authentication.getPrincipal();
            if (!(principal instanceof Long moderatorUserId)) {
                return false;
            }
            return permissionService.hasPermission(moderatorUserId, cleanModule, cleanOp);
        } catch (Exception ex) {
            log.warn("Fail-closed permission check error for module={} op={}: {}", moduleKey, operation, ex.getMessage());
            return false;
        }
    }

    private static boolean hasAuthority(Authentication auth, String target) {
        for (GrantedAuthority authority : auth.getAuthorities()) {
            if (target.equalsIgnoreCase(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
