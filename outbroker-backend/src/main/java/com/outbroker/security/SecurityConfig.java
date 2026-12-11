package com.outbroker.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.outbroker.common.ApiResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CloudflareAccessFilter cloudflareAccessFilter;
    private final AdminRateLimitFilter adminRateLimitFilter;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomerAuthRateLimitFilter customerAuthRateLimitFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(
            CloudflareAccessFilter cloudflareAccessFilter,
            AdminRateLimitFilter adminRateLimitFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CustomerAuthRateLimitFilter customerAuthRateLimitFilter,
            ObjectMapper objectMapper
    ) {
        this.cloudflareAccessFilter = cloudflareAccessFilter;
        this.adminRateLimitFilter = adminRateLimitFilter;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.customerAuthRateLimitFilter = customerAuthRateLimitFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpStatus.UNAUTHORIZED.value());
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(
                                    res.getWriter(),
                                    ApiResponse.error("Authentication is required to access this resource.")
                            );
                        })
                        .accessDeniedHandler((req, res, accessEx) -> {
                            res.setStatus(HttpStatus.FORBIDDEN.value());
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            objectMapper.writeValue(
                                    res.getWriter(),
                                    ApiResponse.error("Access denied: Administrator authorization is required.")
                            );
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/health", "/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/search/properties").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/properties/mine").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/properties/{propertyId:[0-9]+}",
                                "/api/v1/properties/{propertyId:[0-9]+}/images/{imageId:[0-9]+}/content"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/auth/setup-status").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/dev-login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/reset-password",
                                "/api/v1/admin/auth/setup",
                                "/api/v1/admin/auth/login",
                                "/api/v1/admin/auth/refresh"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/auth/me",
                                "/api/v1/admin/permissions/my",
                                "/api/v1/admin/permission-requests/my"
                        ).hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/admin/auth/logout",
                                "/api/v1/admin/auth/change-password"
                        ).hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/permission-requests").hasRole("MODERATOR")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/permission-requests/*/cancel").hasRole("MODERATOR")
                        // Hard non-overridable ADMIN-only boundaries (approval/rejection, governance, settings)
                        .requestMatchers(
                                "/api/v1/admin/users/**",
                                "/api/v1/admin/moderators/**",
                                "/api/v1/admin/settings/**",
                                "/api/v1/admin/permission-requests/**"
                        ).hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/admin/verifications/*/approve",
                                "/api/v1/admin/verifications/*/reject",
                                "/api/v1/admin/properties/*/approve",
                                "/api/v1/admin/properties/*/reject",
                                "/api/v1/admin/properties/*/request-changes",
                                "/api/v1/admin/documents/*/verify",
                                "/api/v1/admin/documents/*/reject",
                                "/api/v1/admin/documents/*/request-resubmission"
                        ).hasRole("ADMIN")
                        // Dynamically permission-evaluated routes (verified per-request via @PreAuthorize(@perm.can(...)))
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/dashboard/summary",
                                "/api/v1/admin/verifications",
                                "/api/v1/admin/verifications/*",
                                "/api/v1/admin/verifications/*/photo",
                                "/api/v1/admin/properties",
                                "/api/v1/admin/properties/*",
                                "/api/v1/admin/properties/*/history",
                                "/api/v1/admin/documents/*/access",
                                "/api/v1/admin/reports",
                                "/api/v1/admin/analytics",
                                "/api/v1/admin/activity-logs"
                        ).hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/admin/properties/*/start-review",
                                "/api/v1/admin/properties/*/assign",
                                "/api/v1/admin/properties/*/suspend",
                                "/api/v1/admin/properties/*/reactivate",
                                "/api/v1/admin/reports/*/resolve"
                        ).hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/v1/admin/properties/*"
                        ).hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(customerAuthRateLimitFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(adminRateLimitFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(cloudflareAccessFilter, AdminRateLimitFilter.class);
        return http.build();
    }
}
