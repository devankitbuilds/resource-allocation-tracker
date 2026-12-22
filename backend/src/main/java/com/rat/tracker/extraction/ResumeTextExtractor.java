
package com.rat.tracker.extraction;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Pattern;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import com.rat.tracker.enums.ExtractionMethod;
import org.springframework.beans.factory.annotation.Value;

@Component
public class ResumeTextExtractor {

    public static final long MINIMUM_TEXT_CHARACTERS = 50;

    private static final float OCR_DPI = 300;

    private static final Pattern HYPHENATED_LINE_BREAK =
            Pattern.compile("(?<=\\p{L})-\\h*\\R\\h*(?=\\p{L})");
    private static final Pattern HORIZONTAL_WHITESPACE = Pattern.compile("[\\t\\x0B\\f ]+");
    private static final Pattern MULTIPLE_BLANK_LINES = Pattern.compile("\\n{3,}");

    private final OcrService ocrService;

    private final int maxPages;

   public ResumeTextExtractor(
        OcrService ocrService,
        @Value("${app.ocr.max-pages:30}") int maxPages) {

    if (maxPages < 1) {
        throw new IllegalArgumentException("Maximum PDF pages must be at least 1");
    }

    this.ocrService = ocrService;
    this.maxPages = maxPages;
}

    public ExtractionResult extract(InputStream pdfContent) throws IOException {
        if (pdfContent == null) {
            throw new IllegalArgumentException("PDF content must not be null");
        }

        byte[] content = pdfContent.readAllBytes();

        try (PDDocument document = Loader.loadPDF(content)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount > maxPages) {
    throw new IOException(
            "PDF exceeds the maximum allowed page count of " + maxPages);
}

            String extractedText = normalize(
                    new PDFTextStripper().getText(document));

            long extractedCharacters = countNonWhitespaceCharacters(extractedText);

            if (extractedCharacters >= MINIMUM_TEXT_CHARACTERS) {
                return new ExtractionResult(
                        extractedText,
                        extractedCharacters,
                        pageCount,
                        ExtractionMethod.PDFBOX);
            }

            String ocrText = extractWithOcr(document);
            String normalizedOcrText = normalize(ocrText);

            return new ExtractionResult(
                    normalizedOcrText,
                    countNonWhitespaceCharacters(normalizedOcrText),
                    pageCount,
                    ocrService.extractionMethod());
        }
    }

    private String extractWithOcr(PDDocument document) throws IOException {
        PDFRenderer renderer = new PDFRenderer(document);
        StringBuilder extractedText = new StringBuilder();

        for (int pageIndex = 0; pageIndex < document.getNumberOfPages(); pageIndex++) {
            BufferedImage image = renderer.renderImageWithDPI(
                    pageIndex,
                    OCR_DPI,
                    ImageType.RGB);

            try {
                String pageText = ocrService.extractText(image);

                if (pageText != null && !pageText.isBlank()) {
                    if (extractedText.length() > 0) {
                        extractedText.append('\n');
                    }
                    extractedText.append(pageText);
                }
            } finally {
                image.flush();
            }
        }

        return extractedText.toString();
    }

    private long countNonWhitespaceCharacters(String text) {
        return text.codePoints()
                .filter(character -> !Character.isWhitespace(character))
                .count();
    }

    public String normalize(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        normalized = HYPHENATED_LINE_BREAK.matcher(normalized).replaceAll("");

        StringBuilder safeText = new StringBuilder(normalized.length());

        for (int index = 0; index < normalized.length(); index++) {
            char character = normalized.charAt(index);

            if (Character.isISOControl(character) && character != '\n' && character != '\t') {
                safeText.append(' ');
            } else {
                safeText.append(character);
            }
        }

        StringBuilder cleanLines = new StringBuilder(safeText.length());

        for (String line : safeText.toString().split("\\n", -1)) {
            String cleanLine = HORIZONTAL_WHITESPACE.matcher(line).replaceAll(" ").trim();

            if (cleanLines.length() > 0) {
                cleanLines.append('\n');
            }

            cleanLines.append(cleanLine);
        }

        return MULTIPLE_BLANK_LINES.matcher(cleanLines.toString())
                .replaceAll("\n\n")
                .trim();
    }

    public record ExtractionResult(
            String text,
            long nonWhitespaceCharacters,
            int pageCount,
            ExtractionMethod extractionMethod) {

        public ExtractionResult(String text, long nonWhitespaceCharacters, int pageCount) {
            this(text, nonWhitespaceCharacters, pageCount, ExtractionMethod.PDFBOX);
        }

        public boolean needsOcr() {
            return nonWhitespaceCharacters < MINIMUM_TEXT_CHARACTERS;
        }
    }
}
