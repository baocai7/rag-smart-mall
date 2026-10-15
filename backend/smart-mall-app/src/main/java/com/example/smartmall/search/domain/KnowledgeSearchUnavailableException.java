package com.example.smartmall.search.domain;

public class KnowledgeSearchUnavailableException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public KnowledgeSearchUnavailableException() {
        super("Knowledge search is temporarily unavailable.");
    }
}
