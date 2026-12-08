package com.outbroker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default PhoneOtpSender when no SMS gateway provider is configured.
 * Explicitly reports unconfigured delivery and never fakes phone verification.
 */
@Component
public class NoOpPhoneOtpSender implements PhoneOtpSender {

    private static final Logger log = LoggerFactory.getLogger(NoOpPhoneOtpSender.class);

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public PhoneOtpDeliveryResult sendPhoneOtp(String phoneNumber, String code) {
        log.info("Phone OTP requested, but no SMS provider is configured. Leaving phone_verified=false.");
        return new PhoneOtpDeliveryResult(
                false,
                false,
                "No SMS provider is configured on this server. Phone verification remains pending (phone_verified=false)."
        );
    }
}
