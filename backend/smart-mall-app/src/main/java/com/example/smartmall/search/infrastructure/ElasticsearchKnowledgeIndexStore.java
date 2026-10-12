package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.domain.KnowledgeIndexStore;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** Create-only writes make retries safe; conflicts are accepted only after read-back verification. */
@Repository
public class ElasticsearchKnowledgeIndexStore implements KnowledgeIndexStore {

    private static final int BATCH_SIZE = 100;
    private final ElasticsearchClient client;

    public ElasticsearchKnowledgeIndexStore(ElasticsearchClient client) { this.client = client; }

    @Override
    public void write(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        validateDimensions(contract, snapshot);
        try {
            for (int from = 0; from < snapshot.documents().size(); from += BATCH_SIZE) {
                List<KnowledgeIndexDocument> batch = snapshot.documents().subList(from,
                        Math.min(from + BATCH_SIZE, snapshot.documents().size()));
                var request = new BulkRequest.Builder().index(contract.physicalIndexName());
                for (var document : batch) {
                    request.operations(operation -> operation.create(create -> create
                            .id(document.documentId()).document(payload(document))));
                }
                var response = client.bulk(request.build());
                if (response.items().size() != batch.size()) { throw failure("bulk item count"); }
                for (int i = 0; i < batch.size(); i++) {
                    var item = response.items().get(i);
                    if (!batch.get(i).documentId().equals(item.id())
                            || (item.status() != 201 && item.status() != 409)) {
                        throw failure("bulk item rejected");
                    }
                }
            }
        } catch (IOException | ElasticsearchException exception) {
            throw failure("transport unavailable");
        }
    }

    @Override
    public void verify(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        validateDimensions(contract, snapshot);
        String index = contract.physicalIndexName();
        try {
            client.indices().refresh(request -> request.index(index));
            var count = client.count(request -> request.index(index).query(query -> query
                    .term(term -> term.field("versionId").value(snapshot.versionId()))));
            if (count.count() != snapshot.documents().size()) { throw failure("version chunk count"); }
            for (int from = 0; from < snapshot.documents().size(); from += BATCH_SIZE) {
                var batch = snapshot.documents().subList(from,
                        Math.min(from + BATCH_SIZE, snapshot.documents().size()));
                var response = client.mget(request -> request.index(index).ids(batch.stream()
                        .map(KnowledgeIndexDocument::documentId).toList()), JsonNode.class);
                if (response.docs().size() != batch.size()) { throw failure("read-back item count"); }
                for (int i = 0; i < batch.size(); i++) {
                    var item = response.docs().get(i);
                    var expected = batch.get(i);
                    if (!item.isResult() || !item.result().found()
                            || !expected.documentId().equals(item.result().id())
                            || !matches(expected, item.result().source())) {
                        throw failure("read-back hash, provenance or vector");
                    }
                }
            }
        } catch (IOException | ElasticsearchException exception) {
            throw failure("transport unavailable");
        }
    }

    private boolean matches(KnowledgeIndexDocument expected, JsonNode actual) {
        if (actual == null || !actual.isObject()) { return false; }
        if (!expected.documentId().equals(actual.path("chunkId").asText())
                || !expected.sourceId().equals(actual.path("sourceId").asText())
                || !expected.versionId().equals(actual.path("versionId").asText())
                || !optionalText(expected.productId(), actual.get("productId"))
                || !optionalInteger(expected.pageFrom(), actual.get("pageFrom"))
                || !optionalInteger(expected.pageTo(), actual.get("pageTo"))
                || !expected.content().equals(actual.path("content").asText())
                || !expected.contentHash().equals(actual.path("contentHash").asText())
                || !expected.contentHash().equals(KnowledgeIndexDocument.sha256(actual.path("content").asText()))) {
            return false;
        }
        JsonNode vector = actual.path("embedding");
        if (!vector.isArray() || vector.size() != expected.embedding().size()) { return false; }
        for (int i = 0; i < vector.size(); i++) {
            if (!vector.get(i).isNumber() || !Double.isFinite(vector.get(i).doubleValue())
                    || Double.compare(vector.get(i).doubleValue(), expected.embedding().get(i)) != 0) {
                return false;
            }
        }
        return true;
    }

    private boolean optionalText(String expected, JsonNode actual) {
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isTextual() && expected.equals(actual.textValue());
    }

    private boolean optionalInteger(Integer expected, JsonNode actual) {
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isIntegralNumber() && actual.canConvertToInt()
                    && expected == actual.intValue();
    }

    private Map<String, Object> payload(KnowledgeIndexDocument document) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chunkId", document.documentId());
        result.put("sourceId", document.sourceId());
        result.put("versionId", document.versionId());
        if (document.productId() != null) { result.put("productId", document.productId()); }
        if (document.pageFrom() != null) {
            result.put("pageFrom", document.pageFrom());
            result.put("pageTo", document.pageTo());
        }
        result.put("contentHash", document.contentHash());
        result.put("content", document.content());
        result.put("embedding", document.embedding());
        return result;
    }

    private void validateDimensions(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        if (snapshot.documents().stream().anyMatch(document ->
                document.embedding().size() != contract.embeddingDimensions())) {
            throw failure("vector dimension");
        }
    }

    private IllegalStateException failure(String reason) {
        return new IllegalStateException("Knowledge index verification/write failed: " + reason + ".");
    }
}
