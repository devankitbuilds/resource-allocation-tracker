package com.rat.tracker.service;

import java.io.IOException;
import java.io.InputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.extraction.ResumeTextExtractor;
import com.rat.tracker.extraction.ResumeTextExtractor.ExtractionResult;
import com.rat.tracker.parser.ParsedResume;
import com.rat.tracker.parser.ResumeParser;
import com.rat.tracker.storage.FileStorageService;
import java.util.Optional;

@Service
public class ResumeExtractionWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(ResumeExtractionWorker.class);
    private static final String INSUFFICIENT_TEXT_MESSAGE =
        "Unable to extract sufficient readable text from this PDF.";
    private static final String EXTRACTION_FAILURE_MESSAGE = "PDF text extraction failed.";

    private final ResumeExtractionStateService extractionStateService;
    private final FileStorageService fileStorageService;
    private final ResumeTextExtractor resumeTextExtractor;
    private final ResumeParser resumeParser;

    public ResumeExtractionWorker(
            ResumeExtractionStateService extractionStateService,
            FileStorageService fileStorageService,
            ResumeTextExtractor resumeTextExtractor,
            ResumeParser resumeParser) {
        this.extractionStateService = extractionStateService;
        this.fileStorageService = fileStorageService;
        this.resumeTextExtractor = resumeTextExtractor;
        this.resumeParser = resumeParser;
    }


public void process(Long sourceDocumentId) {
    if (!extractionStateService.claim(sourceDocumentId)) {
        return;
    }

    // Database lookup stays outside the extraction try-catch.
    Optional<ResumeExtractionStateService.ResumeExtractionInput> optionalInput =
            extractionStateService.findInput(sourceDocumentId);

    if (optionalInput.isEmpty()
            || optionalInput.get().storageKey() == null
            || optionalInput.get().storageKey().isBlank()) {
        extractionStateService.fail(sourceDocumentId, EXTRACTION_FAILURE_MESSAGE);
        return;
    }

    ResumeExtractionStateService.ResumeExtractionInput input = optionalInput.get();

    ExtractionResult result;
    ParsedResume parsedResume = null;
    ImportStatus finalStatus;
    String errorMessage;

    try {
        try (InputStream content = fileStorageService.read(input.storageKey())) {
            result = resumeTextExtractor.extract(content);
        }

        if (result.needsOcr()) {
            finalStatus = ImportStatus.NEEDS_OCR;
            errorMessage = INSUFFICIENT_TEXT_MESSAGE;
        } else {
            parsedResume = resumeParser.parse(input.fileName(), result.text());
            finalStatus = ImportStatus.EXTRACTED;
            errorMessage = null;
        }

    } catch (IOException | RuntimeException exception) {
        LOGGER.warn(
                "Resume extraction failed for source document {} ({})",
                sourceDocumentId,
                exception.getClass().getSimpleName());

        extractionStateService.fail(sourceDocumentId, EXTRACTION_FAILURE_MESSAGE);
        return;
    }

    // Database completion stays outside the extraction try-catch.
    extractionStateService.complete(
            sourceDocumentId,
            result.text(),
            result.extractionMethod(),
            parsedResume,
            finalStatus,
            errorMessage);
}


}
