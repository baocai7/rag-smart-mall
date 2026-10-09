package com.example.smartmall.knowledge.domain;

import java.util.List;

public record ParsedKnowledgeDocument(String title, List<ParsedPage> pages, int charCount) {

    public ParsedKnowledgeDocument {
        pages = List.copyOf(pages);
    }

    public record ParsedPage(Integer pageNumber, String text) {
    }
}
