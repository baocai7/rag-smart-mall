package com.example.smartmall.search.domain;

import java.math.BigInteger;

/** Safe evidence projection returned by the knowledge read model. */
public record KnowledgeSearchHit(String sourceId, String versionId, String chunkId,
        String productId, Integer pageFrom, Integer pageTo, String contentHash,
        String content, double score, KnowledgeSearchRetriever retriever) {

    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    public KnowledgeSearchHit {
        requireId(sourceId, "sourceId");
        requireId(versionId, "versionId");
        if (productId != null) {
            requireId(productId, "productId");
        }
        if (chunkId == null || chunkId.isBlank() || content == null || content.isBlank()
                || content.length() > 32_000 || contentHash == null
                || !contentHash.matches("[0-9a-fA-F]{64}") || !Double.isFinite(score) || score < 0
                || retriever == null || (pageFrom == null) != (pageTo == null)
                || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))
                || !contentHash.equalsIgnoreCase(KnowledgeIndexDocument.sha256(content))) {
            throw new IllegalArgumentException("Knowledge search hit is invalid.");
        }
        contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
    }

    private static void requireId(String value, String field) {
        if (value == null || !value.matches("[1-9][0-9]{0,19}")
                || new BigInteger(value).compareTo(MAX_ID) > 0) {
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
    }
}
