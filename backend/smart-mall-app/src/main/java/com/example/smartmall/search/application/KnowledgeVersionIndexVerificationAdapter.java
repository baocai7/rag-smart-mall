package com.example.smartmall.search.application;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import com.example.smartmall.shared.indexing.KnowledgeChunkProvenance;
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.data.elasticsearch.ResourceNotFoundException;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeVersionIndexVerificationAdapter implements KnowledgeVersionIndexVerificationPort {
    private final ElasticsearchClient client;
    private final ElasticsearchOperations operations;
    private final KnowledgeSearchIndexProvisioner provisioner;

    public KnowledgeVersionIndexVerificationAdapter(ElasticsearchClient client,
            ElasticsearchOperations operations, KnowledgeSearchIndexProvisioner provisioner) {
        this.client = client;
        this.operations = operations;
        this.provisioner = provisioner;
    }

    @Override
    public boolean verify(String sourceId, String versionId, int indexVersion, List<KnowledgeChunkProvenance> chunks) {
        var contract = provisioner.configuredContract();
        if (contract.version() != indexVersion || chunks.isEmpty() || chunks.size() > 10_000) return false;
        try {
            var aliases = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                    .getAliases(contract.readAlias());
            if (aliases == null || !aliases.keySet().equals(Set.of(contract.physicalIndexName()))) return false;
            var count = client.count(request -> request.index(contract.readAlias()).query(query -> query
                    .term(term -> term.field("versionId").value(versionId))));
            if (count.count() != chunks.size()) return false;
            for (int from = 0; from < chunks.size(); from += 100) {
                var batch = chunks.subList(from, Math.min(from + 100, chunks.size()));
                var response = client.mget(request -> request.index(contract.readAlias())
                        .ids(batch.stream().map(KnowledgeChunkProvenance::documentId).toList()), JsonNode.class);
                if (response.docs().size() != batch.size()) return false;
                for (int i = 0; i < batch.size(); i++) {
                    var item = response.docs().get(i);
                    var expected = batch.get(i);
                    if (!item.isResult() || !item.result().found()
                            || !expected.documentId().equals(item.result().id())
                            || !matches(item.result().source(), expected, sourceId, versionId,
                                    contract.embeddingDimensions())) return false;
                }
            }
            return true;
        } catch (ResourceNotFoundException exception) {
            return false;
        } catch (ElasticsearchException exception) {
            if (exception.status() == 404) return false;
            throw unavailable();
        } catch (IOException | org.springframework.dao.DataAccessException exception) {
            throw unavailable();
        }
    }

    private boolean matches(JsonNode actual, KnowledgeChunkProvenance expected,
            String sourceId, String versionId, int dimensions) {
        if (actual == null || !actual.isObject()
                || !expected.documentId().equals(actual.path("chunkId").asText())
                || !sourceId.equals(actual.path("sourceId").asText())
                || !versionId.equals(actual.path("versionId").asText())
                || !expected.contentHash().equals(actual.path("contentHash").asText())
                || !actual.path("content").isTextual()
                || !expected.contentHash().equals(KnowledgeIndexDocument.sha256(actual.path("content").textValue()))
                || !page(expected.pageFrom(), actual.get("pageFrom"))
                || !page(expected.pageTo(), actual.get("pageTo"))) return false;
        var vector = actual.path("embedding");
        if (!vector.isArray() || vector.size() != dimensions) return false;
        boolean nonZero = false;
        for (var value : vector) {
            if (!value.isNumber() || !Double.isFinite(value.doubleValue())
                    || !Float.isFinite(value.floatValue())) return false;
            nonZero |= value.floatValue() != 0;
        }
        return nonZero;
    }

    private boolean page(Integer expected, JsonNode actual) {
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isIntegralNumber() && actual.canConvertToInt()
                    && actual.intValue() == expected;
    }

    private IllegalStateException unavailable() {
        return new IllegalStateException("Knowledge publication index verification is temporarily unavailable.");
    }
}
