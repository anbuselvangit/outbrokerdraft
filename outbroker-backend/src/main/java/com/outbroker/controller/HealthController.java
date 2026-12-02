package com.outbroker.controller;

import com.outbroker.common.ApiResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    @Value("${spring.application.name:outbroker-api}")
    private String serviceName;

    @Value("${outbroker.version:0.1.0-module1}")
    private String appVersion;

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", "UP");
        payload.put("service", serviceName);
        payload.put("version", appVersion);
        payload.put("serverTime", Instant.now().toString());
        return ResponseEntity.ok(ApiResponse.ok("OUTBROKER backend is healthy.", payload));
    }
}
