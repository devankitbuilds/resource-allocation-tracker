
package com.rat.tracker.extraction;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.io.ByteArrayInputStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import java.io.ByteArrayOutputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TesseractOcrServiceIntegrationTests {

    @EnabledIfSystemProperty(
        named = "runTesseractIntegration",
        matches = "true")

    @Test
    void recognizesTextUsingInstalledTesseract() throws IOException {
        BufferedImage image = new BufferedImage(
                1000, 250, BufferedImage.TYPE_INT_RGB);

        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());

            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font("Arial", Font.BOLD, 42));
            graphics.drawString("RESUME OCR TEST", 50, 100);
            graphics.drawString("JAVA SPRING BOOT", 50, 170);
        } finally {
            graphics.dispose();
        }

        try {
            TesseractOcrService service = new TesseractOcrService(
                    "C:/Program Files/Tesseract-OCR/tessdata",
                    "eng");

            String result = service.extractText(image);

            System.out.println("Actual OCR output: " + result);

            assertTrue(
                    result.toUpperCase().contains("RESUME"),
                    "Tesseract should recognize the word RESUME");
        } finally {
            image.flush();
        }
    }


    @EnabledIfSystemProperty(
            named = "runTesseractIntegration",
            matches = "true")
    @Test
    void extractsTextFromScannedPdfUsingTesseract() throws IOException {
        byte[] scannedPdf;

        BufferedImage image = new BufferedImage(
                1200, 400, BufferedImage.TYPE_INT_RGB);

        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());

            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font("Arial", Font.BOLD, 48));
            graphics.drawString("SAMPLE CANDIDATE", 40, 110);
            graphics.drawString("JAVA SPRING BOOT DEVELOPER", 40, 200);
            graphics.drawString("MICROSERVICES POSTGRESQL", 40, 290);
        } finally {
            graphics.dispose();
        }

        try (PDDocument document = new PDDocument();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            PDPage page = new PDPage(
                    new PDRectangle(600, 200));
            document.addPage(page);


            // Embed the generated image as the page content.
            try (PDPageContentStream content =
                    new PDPageContentStream(document, page)) {
                content.drawImage(
                        LosslessFactory.createFromImage(document, image),
                        0, 0, 600, 200);
            }

            document.save(output);
            scannedPdf = output.toByteArray();
        } finally {
            image.flush();
        }

        TesseractOcrService service = new TesseractOcrService(
                "C:/Program Files/Tesseract-OCR/tessdata",
                "eng");

        ResumeTextExtractor extractor = new ResumeTextExtractor(service, 30);

        ResumeTextExtractor.ExtractionResult result =
                extractor.extract(new ByteArrayInputStream(scannedPdf));

        System.out.println("Scanned PDF OCR output: " + result.text());

        assertTrue(result.text().toUpperCase().contains("SAMPLE"));
        assertTrue(result.text().toUpperCase().contains("JAVA"));
        assertFalse(result.needsOcr());
        assertEquals(1, result.pageCount());
    }


    @Test
void rejectsBlankDataPath() {
    assertThrows(
            IllegalArgumentException.class,
            () -> new TesseractOcrService(" ", "eng"));
}

@Test
void rejectsBlankLanguage() {
    assertThrows(
            IllegalArgumentException.class,
            () -> new TesseractOcrService(
                    "C:/Program Files/Tesseract-OCR/tessdata", " "));
}

}
