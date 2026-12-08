package com.outbroker.entity;

import java.util.Locale;
import java.util.Optional;

/**
 * Canonical OUTBROKER user roles aligned strictly with the PostgreSQL V2 CHECK constraint
 * (TENANT, BUYER, OWNER, SELLER, BROKER, ADMIN) across all supported database engines.
 */
public enum UserRole {
    TENANT,
    BUYER,
    OWNER,
    SELLER,
    BROKER,
    MODERATOR,
    ADMIN;

    public boolean isCustomerRole() {
        return this != ADMIN && this != MODERATOR;
    }

    public boolean isAdminPortalRole() {
        return this == ADMIN || this == MODERATOR;
    }

    public boolean canSubmitProperties() {
        return this == OWNER || this == SELLER || this == BROKER;
    }

    public static Optional<UserRole> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UserRole.valueOf(raw.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
