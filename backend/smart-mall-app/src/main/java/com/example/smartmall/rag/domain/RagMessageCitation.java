package com.example.smartmall.rag.domain;

public record RagMessageCitation(
        long id,
        int ordinal,
        String sourceTitle,
        Integer sourceVersion,
        Integer pageNo,
        String quote,
        Long productId) {
}
