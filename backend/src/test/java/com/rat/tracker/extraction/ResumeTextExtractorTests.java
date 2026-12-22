package com.rat.tracker.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rat.tracker.enums.ExtractionMethod;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResumeTextExtractorTests {

    private OcrService ocrService;
    private ResumeTextExtractor extractor;

    @BeforeEach
    void setUp() {
        ocrService = mock(OcrService.class);
        extractor = new ResumeTextExtractor(ocrService, 30);
    }

    @Test
    void extractsAndNormalizesTextFromPdf() throws IOException {
        String text = "Generic document text with enough characters to pass scanned page detection.";

        ResumeTextExtractor.ExtractionResult result =
                extractor.extract(new ByteArrayInputStream(createPdf(text)));

        assertTrue(result.text().contains(text));
        assertTrue(result.nonWhitespaceCharacters() >= ResumeTextExtractor.MINIMUM_TEXT_CHARACTERS);
        assertEquals(1, result.pageCount());
        assertEquals(ExtractionMethod.PDFBOX, result.extractionMethod());
        assertFalse(result.needsOcr());

        verifyNoInteractions(ocrService);
    }

    @Test
    void usesOcrWhenPdfHasNoExtractableText() throws IOException {
        String ocrText = "This is sample text extracted from a scanned resume using local OCR successfully.";

        when(ocrService.extractText(any(BufferedImage.class)))
                .thenReturn(ocrText);
        when(ocrService.extractionMethod())
                .thenReturn(ExtractionMethod.PDFBOX_TESSERACT);

        ResumeTextExtractor.ExtractionResult result =
                extractor.extract(new ByteArrayInputStream(createPdf(null)));

        assertEquals(ocrText, result.text());
        assertTrue(result.nonWhitespaceCharacters() >= ResumeTextExtractor.MINIMUM_TEXT_CHARACTERS);
        assertEquals(1, result.pageCount());
        assertEquals(ExtractionMethod.PDFBOX_TESSERACT, result.extractionMethod());
        assertFalse(result.needsOcr());

        verify(ocrService).extractText(any(BufferedImage.class));
    }

    @Test
    void recordsTheSelectedCloudOcrMethod() throws IOException {
        when(ocrService.extractText(any(BufferedImage.class)))
                .thenReturn("Textract recognized sufficient resume text.");
        when(ocrService.extractionMethod())
                .thenReturn(ExtractionMethod.PDFBOX_TEXTRACT);

        ResumeTextExtractor.ExtractionResult result =
                extractor.extract(new ByteArrayInputStream(createPdf(null)));

        assertEquals(ExtractionMethod.PDFBOX_TEXTRACT, result.extractionMethod());
    }

    @Test
    void joinsHyphenatedLineBreaksAndRemovesControlCharacters() {
        String normalized = extractor.normalize("inter-\nnal\ttext\u0000\n\n\nbody");

        assertEquals("internal text\n\nbody", normalized);
    }

    private byte[] createPdf(String text) throws IOException {
        try (PDDocument document = new PDDocument();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);

            if (text != null) {
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    content.newLineAtOffset(40, 750);
                    content.showText(text);
                    content.endText();
                }
            }

            document.save(output);
            return output.toByteArray();
        }
    }


    @Test
void rejectsPdfExceedingMaximumPageCount() throws IOException {
    ResumeTextExtractor limitedExtractor =
            new ResumeTextExtractor(ocrService, 1);

    IOException exception = assertThrows(
            IOException.class,
            () -> limitedExtractor.extract(
                    new ByteArrayInputStream(createPdfWithPages(2))));

    assertTrue(exception.getMessage().contains("maximum allowed page count"));

    verifyNoInteractions(ocrService);
}

private byte[] createPdfWithPages(int pageCount) throws IOException {
    try (PDDocument document = new PDDocument();
            ByteArrayOutputStream output = new ByteArrayOutputStream()) {

        for (int i = 0; i < pageCount; i++) {
            document.addPage(new PDPage());
        }

        document.save(output);
        return output.toByteArray();
    }
}

}