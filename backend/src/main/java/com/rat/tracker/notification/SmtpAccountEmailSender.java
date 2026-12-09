package com.rat.tracker.notification;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.rat.tracker.enums.UserRole;

@Service
public class SmtpAccountEmailSender implements AccountEmailSender {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String smtpHost;
    private final String fromAddress;

    public SmtpAccountEmailSender(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${app.mail.from:}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.smtpHost = smtpHost;
        this.fromAddress = fromAddress;
    }

    @Override
    public void sendInvitation(
            String recipient,
            UserRole role,
            String temporaryPassword,
            String activationUrl,
            Instant expiresAt) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipient);
        message.setSubject("Your Resource Allocation Tracker account invitation");
        message.setText("""
                You have been invited to Resource Allocation Tracker with the role %s.

                Temporary password: %s

                Activate your account using this link:
                %s

                The invitation and temporary password expire at %s. After activation, sign in
                with the temporary password and change it immediately.
                """.formatted(
                role.name(),
                temporaryPassword,
                activationUrl,
                DateTimeFormatter.ISO_INSTANT.format(expiresAt)));

        try {
            requireMailSender().send(message);
        } catch (MailException exception) {
            throw new AccountEmailDeliveryException("SMTP could not deliver the invitation", exception);
        }
    }

    @Override
    public void sendTemporaryPassword(
            String recipient,
            UserRole role,
            String temporaryPassword,
            Instant expiresAt) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipient);
        message.setSubject("Your Resource Allocation Tracker temporary password");
        message.setText("""
                An administrator reset the password for your Resource Allocation Tracker account (%s).

                Temporary password: %s

                This password expires at %s. Sign in before it expires and change it immediately.
                """.formatted(
                role.name(),
                temporaryPassword,
                DateTimeFormatter.ISO_INSTANT.format(expiresAt)));

        try {
            requireMailSender().send(message);
        } catch (MailException exception) {
            throw new AccountEmailDeliveryException("SMTP could not deliver the temporary password", exception);
        }
    }

    private JavaMailSender requireMailSender() {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || smtpHost.isBlank() || fromAddress.isBlank()) {
            throw new AccountEmailDeliveryException(
                    "Email delivery is not configured; verify SMTP host and sender address");
        }
        return mailSender;
    }
}
