package com.example.smartmall.search.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** One complete immutable knowledge version, not a fragment of a bulk batch. */
public record KnowledgeIndexSnapshot(List<KnowledgeIndexDocument> documents) {

    public KnowledgeIndexSnapshot {
        if (documents == null || documents.isEmpty() || documents.size() > 10_000
                || documents.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("A knowledge snapshot requires 1 to 10000 chunks.");
        }
        documents = List.copyOf(documents);
        var first = documents.getFirst();
        var numbers = new HashSet<Integer>();
        for (var document : documents) {
            if (!document.sourceId().equals(first.sourceId()) || !document.versionId().equals(first.versionId())
                    || !Objects.equals(document.productId(), first.productId())
                    || document.chunkNo() > documents.size() || !numbers.add(document.chunkNo())) {
                throw new IllegalArgumentException("Snapshot must contain one version with consecutive unique chunks.");
            }
        }
    }

    public String versionId() { return documents.getFirst().versionId(); }
}
