package com.rat.tracker.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.ExtractionMethod;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.parser.ParsedResume;
import com.rat.tracker.repository.ImportProfileRepository;
import com.rat.tracker.repository.SourceDocumentRepository;

@Service
public class ResumeExtractionStateService {

    private final SourceDocumentRepository sourceDocumentRepository;
    private final ImportProfileRepository importProfileRepository;

    public ResumeExtractionStateService(
            SourceDocumentRepository sourceDocumentRepository,
            ImportProfileRepository importProfileRepository) {
        this.sourceDocumentRepository = sourceDocumentRepository;
        this.importProfileRepository = importProfileRepository;
    }

    @Transactional
    public boolean claim(Long sourceDocumentId) {
        return sourceDocumentRepository.claimDocumentForExtraction(
                sourceDocumentId,
                ImportStatus.UPLOADED,
                ImportStatus.EXTRACTING) == 1;
    }

    @Transactional(readOnly = true)
    public Optional<ResumeExtractionInput> findInput(Long sourceDocumentId) {
        return sourceDocumentRepository.findById(sourceDocumentId)
                .filter(document -> document.getUploadStatus() == ImportStatus.EXTRACTING)
                .map(document -> new ResumeExtractionInput(document.getS3Key(), document.getFileName()));
    }

    @Transactional
    public void complete(
            Long sourceDocumentId,
            String extractedText,
            ExtractionMethod extractionMethod,
            ParsedResume parsedResume,
            ImportStatus finalStatus,
            String errorMessage) {
        if (finalStatus != ImportStatus.EXTRACTED && finalStatus != ImportStatus.NEEDS_OCR) {
            throw new IllegalArgumentException("Extraction can only complete as EXTRACTED or NEEDS_OCR");
        }

        SourceDocument document = requireExtractingDocument(sourceDocumentId);
        ImportProfile profile = importProfileRepository.findBySourceDocumentId(sourceDocumentId)
                .orElseThrow(() -> new IllegalStateException("Import profile is missing"));
        profile.setExtractionMethod(extractionMethod);
        profile.setExtractedText(extractedText);
        if (parsedResume != null) {
            profile.setExtractedData(parsedResume.extractedData());
            profile.setConfidence(parsedResume.confidence());
        }
        document.setErrorMessage(errorMessage);
        document.setUploadStatus(finalStatus);
    }

    @Transactional
    public void fail(Long sourceDocumentId, String errorMessage) {
        SourceDocument document = requireExtractingDocument(sourceDocumentId);
        document.setErrorMessage(errorMessage);
        document.setUploadStatus(ImportStatus.FAILED);
    }

    private SourceDocument requireExtractingDocument(Long sourceDocumentId) {
        SourceDocument document = sourceDocumentRepository.findById(sourceDocumentId)
                .orElseThrow(() -> new IllegalStateException("Source document is missing"));
        if (document.getUploadStatus() != ImportStatus.EXTRACTING) {
            throw new IllegalStateException("Source document is not being extracted");
        }
        return document;
    }

    public record ResumeExtractionInput(String storageKey, String fileName) {
    }
}
