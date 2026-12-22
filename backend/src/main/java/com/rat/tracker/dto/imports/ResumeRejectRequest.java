package com.rat.tracker.dto.imports;

import jakarta.validation.constraints.Size;

public record ResumeRejectRequest(@Size(max = 2000) String reason) {
}
