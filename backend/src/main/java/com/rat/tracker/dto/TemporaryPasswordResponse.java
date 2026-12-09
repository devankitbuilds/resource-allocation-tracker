package com.rat.tracker.dto;

import java.time.Instant;

public record TemporaryPasswordResponse(
        String email,
        String deliveryStatus,
        String message,
        Instant expiresAt) {
}
