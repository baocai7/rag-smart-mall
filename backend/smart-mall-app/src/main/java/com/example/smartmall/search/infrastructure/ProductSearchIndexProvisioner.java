package com.example.smartmall.search.infrastructure;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import java.util.Map;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.index.AliasAction;
import org.springframework.data.elasticsearch.core.index.AliasActionParameters;
import org.springframework.data.elasticsearch.core.index.AliasActions;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.stereotype.Service;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;

/** Creates a versioned product index and switches its read alias only inside its namespace. */
@Service
public class ProductSearchIndexProvisioner {

    private final ElasticsearchOperations operations;
    private final DeploymentResourceProperties deployment;
    private final ProductSearchIndexProperties properties;

    public ProductSearchIndexProvisioner(ElasticsearchOperations operations,
            DeploymentResourceProperties deployment, ProductSearchIndexProperties properties) {
        this.operations = operations;
        this.deployment = deployment;
        this.properties = properties;
    }

    public ProductSearchIndexContract provision() {
        return provision(configuredContract());
    }

    /** A rebuild may create a new generation, retaining the configured namespace and dimensions. */
    public ProductSearchIndexContract provisionVersion(int generation) {
        var configured = configuredContract();
        return provision(new ProductSearchIndexContract(configured.indexPrefix(), generation,
                configured.embeddingDimensions()));
    }

    private ProductSearchIndexContract provision(ProductSearchIndexContract contract) {
        contract.requireProvisionable();
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        if (!indexOperations.exists()) {
            if (!indexOperations.create(settings(), mapping(contract))) {
                throw new IllegalStateException("Product index could not be created.");
            }
        }
        String mismatch = contractMismatch(indexOperations.getMapping(), mapping(contract), "mapping");
        if (mismatch != null) {
            throw new IllegalStateException(
                    "Product index contract mismatch at " + mismatch + "; use a new index version.");
        }
        return contract;
    }

    /** Publication verifies an existing built generation; it must never create a missing target. */
    public ProductSearchIndexContract verifyVersion(int generation) {
        var configured=configuredContract();
        var contract=new ProductSearchIndexContract(configured.indexPrefix(),generation,configured.embeddingDimensions());
        contract.requireProvisionable();
        var index=operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        if(!index.exists()||contractMismatch(index.getMapping(),mapping(contract),"mapping")!=null)
            throw new IllegalStateException("Built product index is missing or its contract changed.");
        return contract;
    }

    public ProductSearchIndexContract configuredContract() {
        return properties.contract(deployment);
    }

    /** Publish is intentionally a separate call; callers must verify a complete snapshot first. */
    public ProductSearchIndexContract switchReadAlias(String previousPhysicalIndex) {
        ProductSearchIndexContract contract = provision();
        validatePreviousIndex(contract, previousPhysicalIndex);
        AliasActions actions = new AliasActions(new AliasAction.Add(AliasActionParameters.builder()
                .withIndices(contract.physicalIndexName()).withAliases(contract.readAlias())
                .withFilterQuery(NativeQuery.builder().withQuery(query -> query
                        .term(term -> term.field("status").value("ON_SALE"))).build())
                .withIsWriteIndex(false).build()));
        if (previousPhysicalIndex != null && !previousPhysicalIndex.isBlank()
                && !previousPhysicalIndex.equals(contract.physicalIndexName())) {
            actions.add(new AliasAction.Remove(AliasActionParameters.builder()
                    .withIndices(previousPhysicalIndex).withAliases(contract.readAlias()).build()));
        }
        if (!operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())).alias(actions)) {
            throw new IllegalStateException("Product read alias could not be switched.");
        }
        return contract;
    }

    public ProductSearchIndexContract ensureReadAlias() {
        var contract = configuredContract();
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        Map<String, java.util.Set<org.springframework.data.elasticsearch.core.index.AliasData>> aliases;
        try {
            aliases = indexOperations.getAliases(contract.readAlias());
        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException exception) {
            aliases = Map.of();
        }
        if (aliases == null || aliases.isEmpty()) {
            switchReadAlias(null);
        }
        return contract;
    }

    private void validatePreviousIndex(ProductSearchIndexContract contract, String previousPhysicalIndex) {
        if (previousPhysicalIndex == null || previousPhysicalIndex.isBlank()
                || previousPhysicalIndex.equals(contract.physicalIndexName())) {
            return;
        }
        String prefix = contract.indexPrefix() + "_product_v";
        if (!previousPhysicalIndex.startsWith(prefix)
                || !previousPhysicalIndex.substring(prefix.length()).matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("Previous product index is outside the configured index namespace.");
        }
    }

    private Map<String, Object> settings() {
        return Map.of("number_of_shards", 1, "number_of_replicas", 0);
    }

    private Document mapping(ProductSearchIndexContract contract) {
        Document fields = Document.create();
        fields.put("productId", keyword());
        fields.put("productNo", keyword());
        fields.put("title", text(properties.analyzer()));
        fields.put("subtitle", text(properties.analyzer()));
        fields.put("sellingPoints", text(properties.analyzer()));
        fields.put("description", text(properties.analyzer()));
        fields.put("brandId", keyword());
        fields.put("brandName", keyword());
        fields.put("categoryId", keyword());
        fields.put("categoryPath", keyword());
        fields.put("attributes", nested(Map.of(
                "code", keyword(), "name", keyword(), "value", text(properties.analyzer()))));
        fields.put("skuSummaries", nested(Map.of(
                "skuId", keyword(), "code", keyword(), "price", scaledFloat(), "specs", flattened())));
        fields.put("priceMin", scaledFloat());
        fields.put("priceMax", scaledFloat());
        fields.put("stockAvailable", Map.of("type", "boolean"));
        fields.put("status", keyword());
        fields.put("version", Map.of("type", "long"));
        // Keep ES's default strict_date_optional_time||epoch_millis format so the
        // contract remains compatible with both ISO-8601 and epoch-millis writers.
        fields.put("updatedAt", Map.of("type", "date"));
        fields.put("embedding", Map.of("type", "dense_vector", "dims",
                contract.embeddingDimensions(), "index", true, "similarity", "cosine",
                "index_options", Map.of("type", "hnsw", "m", 16, "ef_construction", 100)));
        Document mapping = Document.create();
        mapping.put("dynamic", "strict");
        mapping.put("properties", fields);
        return mapping;
    }

    private Map<String, Object> text(String analyzer) {
        return Map.of("type", "text", "analyzer", analyzer, "search_analyzer",
                "ik_max_word".equals(analyzer) ? "ik_smart" : analyzer);
    }

    private Map<String, Object> nested(Map<String, Object> properties) {
        return Map.of("type", "nested", "dynamic", "strict", "properties", properties);
    }

    private Map<String, Object> keyword() {
        return Map.of("type", "keyword");
    }

    private Map<String, Object> scaledFloat() {
        return Map.of("type", "scaled_float", "scaling_factor", 100);
    }

    private Map<String, Object> flattened() {
        return Map.of("type", "flattened");
    }

    private String contractMismatch(Map<?, ?> actual, Map<?, ?> expected, String path) {
        if (actual == null) {
            return path;
        }
        for (var entry : expected.entrySet()) {
            Object actualValue = actual.get(entry.getKey());
            Object expectedValue = entry.getValue();
            // Elasticsearch may omit search_analyzer when it inherits analyzer.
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
            } else if (!valuesEqual(expectedValue, actualValue)) {
                return path + "." + entry.getKey();
            }
        }
        return null;
    }

    private boolean valuesEqual(Object expected, Object actual) {
        if (expected instanceof Number expectedNumber && actual instanceof Number actualNumber) {
            return Double.compare(expectedNumber.doubleValue(), actualNumber.doubleValue()) == 0;
        }
        return expected == null ? actual == null : expected.equals(actual);
    }
}
