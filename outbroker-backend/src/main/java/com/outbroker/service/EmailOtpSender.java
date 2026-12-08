package com.outbroker.service;

/**
 * Pluggable email delivery contract for customer OTP verification and password reset codes.
 */
public interface EmailOtpSender {

    boolean isConfigured();

    boolean sendEmailOtp(String toEmail, String code, long expiresInMinutes);

    boolean sendPasswordResetCode(String toEmail, String code, long expiresInMinutes);
}
