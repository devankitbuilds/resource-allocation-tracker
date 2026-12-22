package com.rat.tracker.dto.imports;

import com.rat.tracker.enums.ImportStatus;

public record ResumeApprovalResponse(
        Long importId,
        Long resourceId,
        ImportStatus status) {
}
