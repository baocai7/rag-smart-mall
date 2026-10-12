package com.example.smartmall.search.domain;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** Immutable ES payload. IDs and provenance remain separate from vector storage. */
public record KnowledgeIndexDocument(String sourceId, String versionId, String productId,
        int chunkNo, Integer pageFrom, Integer pageTo, String contentHash,
        String content, List<Double> embedding) {

    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    public KnowledgeIndexDocument {
        requireId(sourceId);
        requireId(versionId);
        if (productId != null) { requireId(productId); }
        if (chunkNo < 1 || (pageFrom != null && pageFrom < 1) || (pageTo != null && pageTo < 1)
                || (pageFrom == null) != (pageTo == null)
                || (pageFrom != null && pageTo < pageFrom)) {
            throw new IllegalArgumentException("Knowledge chunk number or page range is invalid.");
        }
        if (content == null || content.isBlank() || content.length() > 32_000
                || !sha256(content).equals(contentHash)) {
            throw new IllegalArgumentException("Knowledge chunk content or hash is invalid.");
        }
        if (embedding == null || embedding.isEmpty() || embedding.stream()
                .anyMatch(value -> value == null || !Double.isFinite(value)
                        || !Float.isFinite(value.floatValue()))
                || embedding.stream().allMatch(value -> value == 0.0)) {
            throw new IllegalArgumentException("Knowledge vector must contain finite non-zero values.");
        }
        embedding = List.copyOf(embedding);
    }

    public String documentId() { return versionId + ":" + chunkNo; }

    public static String sha256(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static void requireId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,19}")
                || new BigInteger(value).compareTo(MAX_ID) > 0) {
            throw new IllegalArgumentException("Knowledge metadata ID must be an unsigned decimal ID.");
        }
    }
}
