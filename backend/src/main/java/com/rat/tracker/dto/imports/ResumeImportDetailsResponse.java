package com.rat.tracker.dto.imports;

import com.fasterxml.jackson.databind.JsonNode;
import com.rat.tracker.enums.ExtractionMethod;
import com.rat.tracker.enums.ImportStatus;

public record ResumeImportDetailsResponse(
        Long importId,
        Long sourceDocumentId,
        String fileName,
        ImportStatus status,
        String errorMessage,
        ExtractionMethod extractionMethod,
        ResumeDraftData extractedData,
        JsonNode confidence) {
}
