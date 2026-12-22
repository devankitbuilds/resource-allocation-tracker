package com.rat.tracker.dto.imports;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResumeDraftData(
        @Size(max = 50) String employeeId,
        @Size(max = 150) String name,
        @Email @Size(max = 255) String email,
        @Size(max = 20) String phone,
        @Size(max = 100) String designation,
        @DecimalMin("0.0") @DecimalMax("999.99") BigDecimal experienceYears,
        @NotNull List<@Size(max = 100) String> skills,
        @NotNull List<@Size(max = 500) String> projects,
        @NotNull List<@Size(max = 500) String> education,
        @NotNull List<@Size(max = 500) String> certifications,
        @NotNull @Size(max = 20) List<@Valid AdditionalDetailData> additionalDetails) {
}
