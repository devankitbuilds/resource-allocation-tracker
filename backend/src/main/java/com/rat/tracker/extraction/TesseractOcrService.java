package com.rat.tracker.extraction;

import java.awt.image.BufferedImage;
import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.rat.tracker.enums.ExtractionMethod;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;

@Service
@ConditionalOnProperty(prefix = "app.ocr", name = "provider", havingValue = "tesseract", matchIfMissing = true)
public class TesseractOcrService implements OcrService {

    private final String dataPath;
    private final String language;

   public TesseractOcrService(
        @Value("${app.ocr.tesseract.datapath}") String dataPath,
        @Value("${app.ocr.tesseract.language:eng}") String language) {

    if (dataPath == null || dataPath.isBlank()) {
        throw new IllegalArgumentException(
                "Tesseract datapath must not be blank");
    }

    if (language == null || language.isBlank()) {
        throw new IllegalArgumentException(
                "Tesseract language must not be blank");
    }

    this.dataPath = dataPath;
    this.language = language;
}

    @Override
    public String extractText(BufferedImage image) throws IOException {
        if (image == null) {
            throw new IllegalArgumentException("Image must not be null");
        }

        ITesseract tesseract = new Tesseract();
        tesseract.setDatapath(dataPath);
        tesseract.setLanguage(language);

        try {
            return tesseract.doOCR(image);
        } catch (TesseractException exception) {
            throw new IOException("Tesseract OCR failed", exception);
        }
    }

    @Override
    public ExtractionMethod extractionMethod() {
        return ExtractionMethod.PDFBOX_TESSERACT;
    }
}