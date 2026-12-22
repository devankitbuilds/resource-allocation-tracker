package com.rat.tracker.dto.imports;

import com.rat.tracker.enums.DuplicateAction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResumeApproveRequest(
        @NotBlank @Size(max = 50) String employeeId,
        DuplicateAction duplicateAction) {
}
