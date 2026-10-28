package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.Refresh;
import co.elastic.clients.elasticsearch._types.VersionType;
import org.elasticsearch.client.ResponseException;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.domain.ProductIndexStore;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import java.io.IOException;
import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Repository;

/** Strict external versions plus durable tombstones prevent stale event resurrection. */
@Repository
public class ElasticsearchProductIndexStore implements ProductIndexStore {

    private final ElasticsearchClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public ElasticsearchProductIndexStore(ElasticsearchClient client) {
        this.client = client;
    }

    @Override
    public WriteOutcome upsert(ProductSearchIndexContract contract, ProductIndexDocument document) {
        contract.requireProvisionable();
        if (document.embedding().size() != contract.embeddingDimensions()) {
            throw new IllegalArgumentException("Product vector dimension differs from the index contract.");
        }
        return write(contract, document.productId(), document.version(), ProductIndexPayload.payload(document));
    }

    @Override
    public WriteOutcome delete(ProductSearchIndexContract contract, String productId, long targetVersion) {
        if (productId == null || !productId.matches("[1-9][0-9]*") || targetVersion < 0
                || targetVersion == Long.MAX_VALUE) {
            throw new IllegalArgumentException("Product delete identity or version is invalid.");
        }
        contract.requireProvisionable();
        // ES physically deleted versions expire after gc_deletes. Retain an OFF_SALE
        // tombstone so any old upsert remains stale even long after a delete event.
        return write(contract, productId, targetVersion, Map.of(
                "productId", productId, "version", targetVersion, "status", "OFF_SALE"));
    }

    private WriteOutcome write(ProductSearchIndexContract contract, String productId,
            long targetVersion, Map<String, Object> payload) {
        boolean applied = false;
        try {
            // MySQL's initial version is zero; ES external version must be >= 1.
            client.index(request -> request.index(contract.physicalIndexName()).id(productId)
                    .version(targetVersion + 1).versionType(VersionType.External).refresh(Refresh.WaitFor)
                    .document(payload));
            applied = true;
        } catch (ElasticsearchException exception) {
            if (exception.status() != 409) {
                throw failure();
            }
        } catch (IOException exception) {
            if (!isConflict(exception)) {
                throw new IllegalStateException("Product index transport failed.");
            }
        }
        try {
            var current = client.get(request -> request.index(contract.physicalIndexName()).id(productId),
                    JsonNode.class);
            if (!current.found() || current.source() == null) {
                throw failure();
            }
            if (current.version() > targetVersion + 1) {
                return WriteOutcome.STALE;
            }
            if (current.version() == targetVersion + 1 && ProductIndexPayload.equivalent(mapper.valueToTree(payload), current.source(), false)) {
                return applied ? WriteOutcome.APPLIED : WriteOutcome.REPLAYED;
            }
            throw new IllegalStateException("Product index has different content at the same version.");
        } catch (IOException | ElasticsearchException exception) {
            throw failure();
        }
    }

    private IllegalStateException failure() {
        // Do not propagate ES request/response bodies into job errors or logs.
        return new IllegalStateException("Product index write or read-back failed.");
    }

    private boolean isConflict(IOException exception) {
        return exception instanceof ResponseException response
                && response.getResponse().getStatusLine().getStatusCode() == 409;
    }
}
