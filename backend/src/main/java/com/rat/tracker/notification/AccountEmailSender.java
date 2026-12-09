package com.rat.tracker.notification;

import java.time.Instant;

import com.rat.tracker.enums.UserRole;

public interface AccountEmailSender {

    void sendInvitation(
            String recipient,
            UserRole role,
            String temporaryPassword,
            String activationUrl,
            Instant expiresAt);

    void sendTemporaryPassword(
            String recipient,
            UserRole role,
            String temporaryPassword,
            Instant expiresAt);
}
