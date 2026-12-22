package com.rat.tracker.extraction;

import java.awt.image.BufferedImage;
import java.io.IOException;

import com.rat.tracker.enums.ExtractionMethod;

public interface OcrService {

    String extractText(BufferedImage image) throws IOException;

    ExtractionMethod extractionMethod();
}