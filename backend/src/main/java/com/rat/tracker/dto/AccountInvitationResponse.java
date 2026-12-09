package com.rat.tracker.dto;

import java.time.Instant;

public record AccountInvitationResponse(
        Long userId,
        String email,
        String deliveryStatus,
        String message,
        Instant expiresAt) {
}
