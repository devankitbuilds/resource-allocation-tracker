package com.rat.tracker.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.rat.tracker.enums.ExtractionMethod;

import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextRequest;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextResponse;

class TextractOcrServiceTests {

    @Test
    void extractsLineBlocksFromTextractResponse() throws Exception {
        TextractClient textractClient = mock(TextractClient.class);
        when(textractClient.detectDocumentText(any(DetectDocumentTextRequest.class)))
                .thenReturn(DetectDocumentTextResponse.builder()
                        .blocks(
                                Block.builder().blockType(BlockType.LINE).text("First line").build(),
                                Block.builder().blockType(BlockType.WORD).text("Ignored word").build(),
                                Block.builder().blockType(BlockType.LINE).text("Second line").build())
                        .build());
        TextractOcrService service = new TextractOcrService(textractClient);
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);

        String text = service.extractText(image);

        assertEquals("First line\nSecond line", text);
        assertEquals(ExtractionMethod.PDFBOX_TEXTRACT, service.extractionMethod());
        ArgumentCaptor<DetectDocumentTextRequest> requestCaptor =
                ArgumentCaptor.forClass(DetectDocumentTextRequest.class);
        verify(textractClient).detectDocumentText(requestCaptor.capture());
        assertTrue(requestCaptor.getValue().document().bytes().asByteArray().length > 0);
        image.flush();
    }

    @Test
    void rejectsNullImage() {
        TextractOcrService service = new TextractOcrService(mock(TextractClient.class));

        assertThrows(IllegalArgumentException.class, () -> service.extractText(null));
    }
}
