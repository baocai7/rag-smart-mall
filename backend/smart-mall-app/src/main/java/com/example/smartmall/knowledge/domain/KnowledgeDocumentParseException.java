package com.example.smartmall.knowledge.domain;

public class KnowledgeDocumentParseException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    private final String code;

    public KnowledgeDocumentParseException(String code, String message) {
        super(message);
        this.code = code;
    }

    public KnowledgeDocumentParseException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
