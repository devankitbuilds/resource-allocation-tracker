package com.rat.tracker.dto.imports;

import com.rat.tracker.enums.ImportStatus;

public record ResumeUploadResponse(
        Long sourceDocumentId,
        Long importId,
        ImportStatus status,
        boolean duplicateWarning) {
}
