package com.outbroker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * SMTP-backed email sender configured via environment variables (MAIL_HOST, MAIL_PORT,
 * MAIL_USERNAME, MAIL_PASSWORD, MAIL_FROM). Never logs plaintext OTP or reset codes.
 */
@Component
public class SmtpEmailOtpSender implements EmailOtpSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailOtpSender.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String fromAddress;

    public SmtpEmailOtpSender(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${outbroker.mail.from:no-reply@outbroker.in}") String fromAddress
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost == null ? "" : mailHost.trim();
        this.fromAddress = (fromAddress == null || fromAddress.isBlank())
                ? "no-reply@outbroker.in"
                : fromAddress.trim();
    }

    @Override
    public boolean isConfigured() {
        return !mailHost.isBlank() && mailSenderProvider.getIfAvailable() != null;
    }

    @Override
    public boolean sendEmailOtp(String toEmail, String code, long expiresInMinutes) {
        String subject = "OUTBROKER — Verify your email address";
        String body = "Your OUTBROKER email verification code is: " + code
                + "\n\nThis code expires in " + expiresInMinutes + " minutes and can only be used once."
                + "\nIf you did not request this code, you can safely ignore this message.";
        return send(toEmail, subject, body);
    }

    @Override
    public boolean sendPasswordResetCode(String toEmail, String code, long expiresInMinutes) {
        String subject = "OUTBROKER — Password reset verification code";
        String body = "Your OUTBROKER password reset code is: " + code
                + "\n\nThis code expires in " + expiresInMinutes + " minutes and can only be used once."
                + "\nIf you did not request a password reset, please ignore this email.";
        return send(toEmail, subject, body);
    }

    private boolean send(String toEmail, String subject, String body) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (mailHost.isBlank() || sender == null) {
            log.warn("SMTP mail host is not configured; email delivery skipped for subject='{}'.", subject);
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            return true;
        } catch (MailException ex) {
            log.error("Failed to send SMTP email for subject='{}': {}", subject, ex.getMessage());
            return false;
        }
    }
}
