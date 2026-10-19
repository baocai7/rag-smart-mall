package com.example.smartmall.search.infrastructure;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import java.util.Map;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.index.AliasAction;
import org.springframework.data.elasticsearch.core.index.AliasActionParameters;
import org.springframework.data.elasticsearch.core.index.AliasActions;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.stereotype.Service;

/** Creates a versioned knowledge index and switches its read alias atomically. */
@Service
public class KnowledgeSearchIndexProvisioner {

    private final ElasticsearchOperations operations;
    private final DeploymentResourceProperties deployment;
    private final KnowledgeSearchIndexProperties properties;

    public KnowledgeSearchIndexProvisioner(ElasticsearchOperations operations,
            DeploymentResourceProperties deployment, KnowledgeSearchIndexProperties properties) {
        this.operations = operations;
        this.deployment = deployment;
        this.properties = properties;
    }

    public KnowledgeSearchIndexContract provision() {
        KnowledgeSearchIndexContract contract = configuredContract();
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        if (!indexOperations.exists()) {
            if (!indexOperations.create(settings(contract), mapping(contract))) {
                throw new IllegalStateException("Knowledge index could not be created.");
            }
        }
        String mismatch = contractMismatch(indexOperations.getMapping(), mapping(contract), "mapping");
        if (mismatch != null) {
            throw new IllegalStateException(
                    "Knowledge index contract mismatch at " + mismatch + "; use a new index version.");
        }
        return contract;
    }

    public KnowledgeSearchIndexContract configuredContract() {
        return properties.contract(deployment);
    }

    /** Per-document jobs may initialize the alias but must never replace another generation. */
    public KnowledgeSearchIndexContract ensureReadAlias(String verifiedPhysicalIndex) {
        var contract = configuredContract();
        if (!contract.physicalIndexName().equals(verifiedPhysicalIndex)) {
            throw new IllegalStateException("Verified knowledge index differs from the configured generation.");
        }
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        Map<String, java.util.Set<org.springframework.data.elasticsearch.core.index.AliasData>> aliases;
        try {
            aliases = indexOperations.getAliases(contract.readAlias());
        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException exception) {
            aliases = Map.of();
        }
        if (aliases == null) {
            throw new IllegalStateException("Knowledge alias state could not be read.");
        }
        if (!aliases.isEmpty() && !aliases.keySet().equals(java.util.Set.of(verifiedPhysicalIndex))) {
            throw new IllegalStateException("Knowledge alias points to another generation; a full rebuild is required.");
        }
        if (aliases.isEmpty()) {
            switchReadAlias(null);
        }
        var confirmed = indexOperations.getAliases(contract.readAlias());
        if (confirmed == null || !confirmed.keySet().equals(java.util.Set.of(verifiedPhysicalIndex))) {
            throw new IllegalStateException("Knowledge read alias could not be confirmed.");
        }
        return contract;
    }

    private String contractMismatch(Map<?, ?> actual, Map<?, ?> expected, String path) {
        if (actual == null) {
            return path;
        }
        for (var entry : expected.entrySet()) {
            Object actualValue = actual.get(entry.getKey());
            Object expectedValue = entry.getValue();
            // ES omits search_analyzer when it inherits analyzer.
            if ("search_analyzer".equals(entry.getKey()) && actualValue == null) {
                actualValue = actual.get("analyzer");
            }
            if (expectedValue instanceof Map<?, ?> expectedMap) {
                if (!(actualValue instanceof Map<?, ?> actualMap)) {
                    return path + "." + entry.getKey();
                }
                String mismatch = contractMismatch(actualMap, expectedMap, path + "." + entry.getKey());
                if (mismatch != null) {
                    return mismatch;
                }
            } else if (!expectedValue.equals(actualValue)) {
                return path + "." + entry.getKey();
            }
        }
        return null;
    }

    public KnowledgeSearchIndexContract switchReadAlias(String previousPhysicalIndex) {
        KnowledgeSearchIndexContract contract = provision();
        validatePreviousIndex(contract, previousPhysicalIndex);
        AliasActionParameters.Builder addParameters = AliasActionParameters.builder()
                .withIndices(contract.physicalIndexName()).withAliases(contract.readAlias())
                .withIsWriteIndex(false);
        AliasActions actions = new AliasActions(new AliasAction.Add(addParameters.build()));
        if (previousPhysicalIndex != null && !previousPhysicalIndex.isBlank()
                && !previousPhysicalIndex.equals(contract.physicalIndexName())) {
            actions.add(new AliasAction.Remove(AliasActionParameters.builder()
                    .withIndices(previousPhysicalIndex).withAliases(contract.readAlias()).build()));
        }
        if (!operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())).alias(actions)) {
            throw new IllegalStateException("Knowledge read alias could not be switched.");
        }
        return contract;
    }

    private void validatePreviousIndex(KnowledgeSearchIndexContract contract, String previousPhysicalIndex) {
        if (previousPhysicalIndex == null || previousPhysicalIndex.isBlank()
                || previousPhysicalIndex.equals(contract.physicalIndexName())) {
            return;
        }
        String prefix = contract.indexPrefix() + "_knowledge_chunk_v";
        if (!previousPhysicalIndex.startsWith(prefix)
                || !previousPhysicalIndex.substring(prefix.length()).matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Previous knowledge index is outside the configured index namespace.");
        }
    }

    private Map<String, Object> settings(KnowledgeSearchIndexContract contract) {
        return Map.of(
                "number_of_shards", 1,
                "number_of_replicas", 0);
    }

    private Document mapping(KnowledgeSearchIndexContract contract) {
        Document properties = Document.create();
        properties.put("chunkId", keyword());
        properties.put("sourceId", keyword());
        properties.put("versionId", keyword());
        properties.put("productId", keyword());
        properties.put("contentHash", keyword());
        properties.put("pageFrom", integer());
        properties.put("pageTo", integer());
        properties.put("content", Map.of("type", "text", "analyzer", contract.analyzer(),
                "search_analyzer", contract.analyzer()));
        properties.put("embedding", Map.of("type", "dense_vector", "dims",
                contract.embeddingDimensions(), "index", true, "similarity", "cosine",
                "index_options", Map.of("type", "hnsw", "m", 16, "ef_construction", 100)));
        Document mapping = Document.create();
        mapping.put("dynamic", "strict");
        mapping.put("properties", properties);
        return mapping;
    }

    private Map<String, Object> keyword() {
        return Map.of("type", "keyword");
    }

    private Map<String, Object> integer() {
        return Map.of("type", "integer");
    }
}
