package com.outbroker.service;

/**
 * Pluggable SMS provider contract for customer phone OTP delivery.
 * Implementations must NEVER fake verification when no SMS gateway is configured.
 */
public interface PhoneOtpSender {

    record PhoneOtpDeliveryResult(
            boolean delivered,
            boolean providerConfigured,
            String message
    ) {}

    boolean isConfigured();

    PhoneOtpDeliveryResult sendPhoneOtp(String phoneNumber, String code);
}
