package com.example.smartmall.search.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** Immutable naming and dimension contract for versioned knowledge indices. */
public record KnowledgeSearchIndexContract(String indexPrefix, int version,
        Integer embeddingDimensions, String analyzer) {

    private static final Pattern PREFIX = Pattern.compile("[a-z0-9](?:[a-z0-9_-]{0,62})");

    public KnowledgeSearchIndexContract {
        Objects.requireNonNull(indexPrefix, "indexPrefix must not be null");
        Objects.requireNonNull(analyzer, "analyzer must not be null");
        indexPrefix = indexPrefix.trim().toLowerCase(Locale.ROOT);
        analyzer = analyzer.trim();
        if (!PREFIX.matcher(indexPrefix).matches()) {
            throw new IllegalArgumentException("indexPrefix must be 1-63 lowercase characters");
        }
        if (version < 1) {
            throw new IllegalArgumentException("version must be positive");
        }
        if (embeddingDimensions == null || embeddingDimensions < 1) {
            throw new IllegalArgumentException("embeddingDimensions must be locked before provisioning");
        }
        if (analyzer.isBlank()) {
            throw new IllegalArgumentException("analyzer must not be blank");
        }
    }

    public String physicalIndexName() {
        return indexPrefix + "_knowledge_chunk_v" + version;
    }

    public String readAlias() {
        return indexPrefix + "_knowledge_active";
    }
}
