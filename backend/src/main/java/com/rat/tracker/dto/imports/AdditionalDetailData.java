package com.rat.tracker.dto.imports;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdditionalDetailData(
        @NotBlank @Size(max = 40) String label,
        @NotBlank @Size(max = 500) String value,
        String confidence) {

    public AdditionalDetailData(String label, String value) {
        this(label, value, "LOW");
    }
}
