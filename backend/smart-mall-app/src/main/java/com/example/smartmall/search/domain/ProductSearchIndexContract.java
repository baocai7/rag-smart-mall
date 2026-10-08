package com.example.smartmall.search.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Naming and provisioning guard for the rebuildable product search read model.
 *
 * <p>The embedding dimension is intentionally nullable while OQ-02 is open.
 * A formal index may only be provisioned after the dimension has been locked.
 */
public record ProductSearchIndexContract(
        String indexPrefix,
        int version,
        Integer embeddingDimensions) {

    private static final Pattern INDEX_PREFIX = Pattern.compile("[a-z0-9](?:[a-z0-9_-]{0,62})");

    public ProductSearchIndexContract {
        Objects.requireNonNull(indexPrefix, "indexPrefix must not be null");
        indexPrefix = indexPrefix.trim().toLowerCase(Locale.ROOT);
        if (!INDEX_PREFIX.matcher(indexPrefix).matches()) {
            throw new IllegalArgumentException(
                    "indexPrefix must be 1-63 lowercase letters, digits, '_' or '-'.");
        }
        if (version < 1) {
            throw new IllegalArgumentException("version must be a positive integer.");
        }
        if (embeddingDimensions != null && embeddingDimensions < 1) {
            throw new IllegalArgumentException("embeddingDimensions must be positive when supplied.");
        }
    }

    public String physicalIndexName() {
        return indexPrefix + "_product_v" + version;
    }

    public String readAlias() {
        return indexPrefix + "_product_read";
    }

    public boolean embeddingDimensionLocked() {
        return embeddingDimensions != null;
    }

    public void requireProvisionable() {
        if (!embeddingDimensionLocked()) {
            throw new IllegalStateException(
                    "Cannot provision product search index before OQ-02 locks embedding dimension.");
        }
    }
}
