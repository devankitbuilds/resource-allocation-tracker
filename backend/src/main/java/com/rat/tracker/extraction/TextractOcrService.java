package com.rat.tracker.extraction;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.rat.tracker.enums.ExtractionMethod;

import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextRequest;
import software.amazon.awssdk.services.textract.model.Document;

@Service
@ConditionalOnProperty(prefix = "app.ocr", name = "provider", havingValue = "textract")
public class TextractOcrService implements OcrService {

    private final TextractClient textractClient;

    public TextractOcrService(TextractClient textractClient) {
        this.textractClient = textractClient;
    }

    @Override
    public String extractText(BufferedImage image) throws IOException {
        if (image == null) {
            throw new IllegalArgumentException("Image must not be null");
        }

        byte[] imageBytes;
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", output)) {
                throw new IOException("PNG image encoding is unavailable");
            }
            imageBytes = output.toByteArray();
        }

        try {
            return textractClient.detectDocumentText(DetectDocumentTextRequest.builder()
                            .document(Document.builder()
                                    .bytes(SdkBytes.fromByteArray(imageBytes))
                                    .build())
                            .build())
                    .blocks()
                    .stream()
                    .filter(block -> block.blockType() == BlockType.LINE)
                    .map(Block::text)
                    .filter(text -> text != null && !text.isBlank())
                    .collect(Collectors.joining("\n"));
        } catch (SdkException exception) {
            throw new IOException("Textract OCR failed", exception);
        }
    }

    @Override
    public ExtractionMethod extractionMethod() {
        return ExtractionMethod.PDFBOX_TEXTRACT;
    }
}
