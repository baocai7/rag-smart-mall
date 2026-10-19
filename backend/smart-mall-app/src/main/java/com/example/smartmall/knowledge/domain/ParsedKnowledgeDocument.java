package com.example.smartmall.knowledge.domain;

import java.util.List;

public record ParsedKnowledgeDocument(String title, List<ParsedPage> pages,
        int charCount, boolean requiresReview, String parserVersion) {

    public ParsedKnowledgeDocument(String title, List<ParsedPage> pages, int charCount) {
        this(title, pages, charCount, false, "tika-pdfbox-v1");
    }

    public ParsedKnowledgeDocument(String title, List<ParsedPage> pages,
            int charCount, boolean requiresReview) {
        this(title, pages, charCount, requiresReview, "tika-pdfbox-v1");
    }

    public ParsedKnowledgeDocument {
        pages = List.copyOf(pages);
        parserVersion = parserVersion == null ? "" : parserVersion.strip();
        if (parserVersion.isEmpty() || parserVersion.length() > 64) {
            throw new IllegalArgumentException("parserVersion must contain 1 to 64 characters");
        }
    }

    public record ParsedPage(Integer pageNumber, String text) {
    }
}
