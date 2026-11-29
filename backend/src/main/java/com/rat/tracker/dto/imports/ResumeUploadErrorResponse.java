package com.rat.tracker.dto.imports;

import java.time.Instant;

public record ResumeUploadErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String errorCode,
        String message) {
}
