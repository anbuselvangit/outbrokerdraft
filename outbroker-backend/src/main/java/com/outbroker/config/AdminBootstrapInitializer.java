package com.outbroker.config;

import com.outbroker.service.AdminAuthService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Synchronizes the environment-configured initial Admin account on startup when
 * OUTBROKER_ADMIN_EMAIL and OUTBROKER_ADMIN_PASSWORD are provided.
 */
@Component
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final AdminAuthService adminAuthService;

    public AdminBootstrapInitializer(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @Override
    public void run(ApplicationArguments args) {
        adminAuthService.ensureEnvAdminProvisioned();
    }
}
