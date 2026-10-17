package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.RagMessageCitation;

public record RagMessageCitationResponse(
        int ordinal,
        String sourceTitle,
        Integer sourceVersion,
        Integer pageNo,
        String quote,
        String productId) {

    public static RagMessageCitationResponse from(RagMessageCitation citation) {
        return new RagMessageCitationResponse(citation.ordinal(), citation.sourceTitle(),
                citation.sourceVersion(), citation.pageNo(), citation.quote(),
                citation.productId() == null ? null : Long.toUnsignedString(citation.productId()));
    }
}
