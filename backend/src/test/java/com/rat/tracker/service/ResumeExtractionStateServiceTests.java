
package com.rat.tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rat.tracker.entity.ImportProfile;
import com.rat.tracker.entity.SourceDocument;
import com.rat.tracker.enums.ExtractionMethod;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.repository.ImportProfileRepository;
import com.rat.tracker.repository.SourceDocumentRepository;

class ResumeExtractionStateServiceTests {

    private final SourceDocumentRepository sourceDocumentRepository =
            org.mockito.Mockito.mock(SourceDocumentRepository.class);

    private final ImportProfileRepository importProfileRepository =
            org.mockito.Mockito.mock(ImportProfileRepository.class);

    private final ResumeExtractionStateService service =
            new ResumeExtractionStateService(
                    sourceDocumentRepository,
                    importProfileRepository);

    private SourceDocument document;
    private ImportProfile profile;

    @BeforeEach
    void setUp() {
        document = new SourceDocument();
        document.setId(42L);
        document.setUploadStatus(ImportStatus.EXTRACTING);

        profile = new ImportProfile();
        profile.setSourceDocument(document);
    }

    @Test
    void claimsUploadedDocumentSuccessfully() {
        when(sourceDocumentRepository.claimDocumentForExtraction(
                42L,
                ImportStatus.UPLOADED,
                ImportStatus.EXTRACTING)).thenReturn(1);

        assertTrue(service.claim(42L));
    }

    @Test
    void doesNotClaimDocumentAlreadyClaimedByAnotherWorker() {
        when(sourceDocumentRepository.claimDocumentForExtraction(
                42L,
                ImportStatus.UPLOADED,
                ImportStatus.EXTRACTING)).thenReturn(0);

        assertFalse(service.claim(42L));
    }

    @Test
    void returnsInputForDocumentBeingExtracted() {
        document.setS3Key("stored/resume.pdf");
        document.setFileName("resume.pdf");

        when(sourceDocumentRepository.findById(42L))
                .thenReturn(Optional.of(document));

        var result = service.findInput(42L);

        assertTrue(result.isPresent());
        assertEquals("stored/resume.pdf", result.get().storageKey());
        assertEquals("resume.pdf", result.get().fileName());
    }

    @Test
    void doesNotReturnInputWhenDocumentIsNotBeingExtracted() {
        document.setUploadStatus(ImportStatus.UPLOADED);

        when(sourceDocumentRepository.findById(42L))
                .thenReturn(Optional.of(document));

        assertTrue(service.findInput(42L).isEmpty());
    }

    @Test
    void completesExtractionAndUpdatesDocumentAndProfile() {
        when(sourceDocumentRepository.findById(42L))
                .thenReturn(Optional.of(document));

        when(importProfileRepository.findBySourceDocumentId(42L))
                .thenReturn(Optional.of(profile));

        service.complete(
                42L,
                "Extracted resume text",
                ExtractionMethod.PDFBOX_TESSERACT,
                null,
                ImportStatus.EXTRACTED,
                null);

        assertEquals("Extracted resume text", profile.getExtractedText());
        assertEquals(ExtractionMethod.PDFBOX_TESSERACT, profile.getExtractionMethod());
        assertEquals(ImportStatus.EXTRACTED, document.getUploadStatus());
    }

    @Test
    void failsExtractionAndStoresErrorMessage() {
        when(sourceDocumentRepository.findById(42L))
                .thenReturn(Optional.of(document));

        service.fail(42L, "PDF text extraction failed.");

        assertEquals(ImportStatus.FAILED, document.getUploadStatus());
        assertEquals("PDF text extraction failed.", document.getErrorMessage());
    }

    @Test
    void rejectsInvalidFinalStatusBeforeUpdatingDatabase() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.complete(
                        42L,
                        "Some text",
                        ExtractionMethod.PDFBOX,
                        null,
                        ImportStatus.FAILED,
                        null));

        verifyNoInteractions(sourceDocumentRepository, importProfileRepository);
    }
}
