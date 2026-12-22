package com.rat.tracker.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rat.tracker.enums.ExtractionMethod;
import com.rat.tracker.enums.ImportStatus;
import com.rat.tracker.extraction.ResumeTextExtractor;
import com.rat.tracker.extraction.ResumeTextExtractor.ExtractionResult;
import com.rat.tracker.parser.ParsedResume;
import com.rat.tracker.parser.ResumeParser;
import com.rat.tracker.storage.FileStorageService;

class ResumeExtractionWorkerTests {

    private final ResumeExtractionStateService stateService =
            org.mockito.Mockito.mock(ResumeExtractionStateService.class);
    private final FileStorageService storage = org.mockito.Mockito.mock(FileStorageService.class);
    private final ResumeTextExtractor textExtractor = org.mockito.Mockito.mock(ResumeTextExtractor.class);
    private final ResumeParser parser = org.mockito.Mockito.mock(ResumeParser.class);
    private final ResumeExtractionWorker worker =
            new ResumeExtractionWorker(stateService, storage, textExtractor, parser);

    @BeforeEach
    void setUp() {
        when(stateService.claim(42L)).thenReturn(true);
        when(stateService.findInput(42L)).thenReturn(
                Optional.of(new ResumeExtractionStateService.ResumeExtractionInput("stored-key", "file.pdf")));
    }

    @Test
    void extractsParsesAndPersistsTextAfterClaimingTheDocument() throws IOException {
        when(storage.read("stored-key")).thenReturn(new ByteArrayInputStream(new byte[] {1}));
        when(textExtractor.extract(any())).thenReturn(new ExtractionResult(
                "A sufficiently long generic document text for extraction.", 52, 1,ExtractionMethod.PDFBOX));
        ObjectMapper mapper = new ObjectMapper();
        when(parser.parse("file.pdf", "A sufficiently long generic document text for extraction."))
                .thenReturn(new ParsedResume(mapper.createObjectNode(), mapper.createObjectNode()));

        worker.process(42L);

        verify(stateService).complete(
                eq(42L),
                eq("A sufficiently long generic document text for extraction."),
                eq(ExtractionMethod.PDFBOX),
                any(ParsedResume.class),
                eq(ImportStatus.EXTRACTED),
                isNull());
    }

    @Test
    void recordsInsufficientOcrTextWithoutInvokingParser() throws IOException {
        when(storage.read("stored-key")).thenReturn(new ByteArrayInputStream(new byte[] {1}));
        when(textExtractor.extract(any())).thenReturn(new ExtractionResult("short text", 10, 1,ExtractionMethod.PDFBOX_TESSERACT));

        worker.process(42L);

        verify(stateService).complete(
                42L,
                "short text",
                ExtractionMethod.PDFBOX_TESSERACT,
                null,
                ImportStatus.NEEDS_OCR,
                "Unable to extract sufficient readable text from this PDF.");
        verify(parser, never()).parse(any(), any());
    }

    @Test
    void marksStorageOrPdfReadFailuresAsFailedWithoutExposingExceptionDetails() throws IOException {
        when(storage.read("stored-key")).thenThrow(new IOException("storage path detail"));

        worker.process(42L);

        verify(stateService).fail(42L, "PDF text extraction failed.");
    }

    @Test
    void ignoresDocumentThatAnotherWorkerAlreadyClaimed() {
        when(stateService.claim(42L)).thenReturn(false);

        worker.process(42L);

        verify(stateService, never()).findInput(42L);
    }


       @Test
        void parsesAndPersistsTextExtractedUsingTesseract() throws IOException {
        String ocrText = "A sufficiently long resume extracted using Tesseract OCR.";

        when(storage.read("stored-key"))
                .thenReturn(new ByteArrayInputStream(new byte[] {1}));

        when(textExtractor.extract(any())).thenReturn(
                new ExtractionResult(
                        ocrText,
                        55,
                        1,
                        ExtractionMethod.PDFBOX_TESSERACT));

        ObjectMapper mapper = new ObjectMapper();

        when(parser.parse("file.pdf", ocrText))
                .thenReturn(new ParsedResume(
                        mapper.createObjectNode(),
                        mapper.createObjectNode()));

        worker.process(42L);

        verify(stateService).complete(
                eq(42L),
                eq(ocrText),
                eq(ExtractionMethod.PDFBOX_TESSERACT),
                any(ParsedResume.class),
                eq(ImportStatus.EXTRACTED),
                isNull());
        }



@Test
void marksUnexpectedParserRuntimeFailuresAsFailed() throws IOException {
    String resumeText = "A sufficiently long generic document text for extraction.";

    when(storage.read("stored-key"))
            .thenReturn(new ByteArrayInputStream(new byte[] {1}));

    when(textExtractor.extract(any()))
            .thenReturn(new ExtractionResult(
                    resumeText,
                    52,
                    1,
                    ExtractionMethod.PDFBOX));

    when(parser.parse("file.pdf", resumeText))
            .thenThrow(new IllegalStateException("internal parser details"));

    worker.process(42L);

    verify(stateService).fail(42L, "PDF text extraction failed.");
}
}
