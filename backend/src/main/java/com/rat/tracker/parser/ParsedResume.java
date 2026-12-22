package com.rat.tracker.parser;

import com.fasterxml.jackson.databind.node.ObjectNode;

public record ParsedResume(ObjectNode extractedData, ObjectNode confidence) {
}
