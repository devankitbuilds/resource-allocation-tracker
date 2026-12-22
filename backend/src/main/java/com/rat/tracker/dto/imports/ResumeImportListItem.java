package com.rat.tracker.dto.imports;

import com.rat.tracker.enums.ImportStatus;

public record ResumeImportListItem(
        Long importId,
        Long sourceDocumentId,
        String fileName,
        ImportStatus status,
        String errorMessage) {
}
