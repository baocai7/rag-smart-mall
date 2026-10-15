package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.domain.KnowledgeSearchPage;
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
import com.example.smartmall.search.domain.KnowledgeSearchStore;
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Reads only the published knowledge alias; no physical-index or MySQL fallback is allowed. */
@Repository
public class ElasticsearchKnowledgeSearchStore implements KnowledgeSearchStore {

    private final ElasticsearchClient client;

    public ElasticsearchKnowledgeSearchStore(ElasticsearchClient client) {
        this.client = client;
    }

    @Override
    public KnowledgeSearchPage search(KnowledgeSearchIndexContract contract,
            KnowledgeSearchQuery query) {
        if (contract == null || query == null) {
            throw new IllegalArgumentException("Knowledge search contract and query are required.");
        }
        if (query.vectorQuery() && query.embedding().size() != contract.embeddingDimensions()) {
            throw new IllegalArgumentException("Knowledge query vector dimension differs from the index contract.");
        }
        Query filters = filters(query);
        try {
            var request = new co.elastic.clients.elasticsearch.core.SearchRequest.Builder()
                    .index(contract.readAlias()).size(query.limit())
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    .timeout("3s").trackTotalHits(total -> total.enabled(true))
                    .source(source -> source.filter(filter -> filter.includes("chunkId", "sourceId",
                            "versionId", "productId", "pageFrom", "pageTo", "contentHash", "content")));
            if (query.vectorQuery()) {
                request.knn(knn -> knn.field("embedding")
                        .queryVector(query.embedding().stream().map(Double::floatValue).toList())
                        .k(query.limit()).numCandidates(Math.max(100, query.limit() * 10)).filter(filters));
            } else {
                request.query(Query.of(builder -> builder.bool(bool -> bool
                        .must(must -> must.multiMatch(match -> match.query(query.text())
                                .type(TextQueryType.BestFields).fields("content")))
                        .filter(filters))));
            }
            request.sort(sort -> sort.score(score -> score.order(SortOrder.Desc)))
                    .sort(sort -> sort.field(field -> field.field("chunkId").order(SortOrder.Asc)));
            var response = client.search(request.build(), JsonNode.class);
            if (response.timedOut() || response.shards().failed().longValue() > 0
                    || response.hits().total() == null) {
                throw new KnowledgeSearchUnavailableException();
            }
            List<KnowledgeSearchHit> hits = new ArrayList<>();
            for (var hit : response.hits().hits()) {
                if (hit.id() == null || hit.source() == null) {
                    throw new KnowledgeSearchUnavailableException();
                }
                hits.add(toHit(hit.id(), hit.score(), hit.source(), query.retriever()));
            }
            return new KnowledgeSearchPage(hits, response.hits().total().value(), !query.vectorQuery(),
                    query.retriever());
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof KnowledgeSearchUnavailableException unavailable) {
                throw unavailable;
            }
            throw new KnowledgeSearchUnavailableException();
        }
    }

    private Query filters(KnowledgeSearchQuery query) {
        List<Query> filters = new ArrayList<>();
        filters.add(Query.of(builder -> builder.terms(terms -> terms.field("versionId")
                .terms(values -> values.value(query.activeVersionIds().stream()
                        .map(FieldValue::of).toList())))));
        if (query.sourceId() != null) {
            filters.add(Query.of(builder -> builder.term(term -> term.field("sourceId")
                    .value(query.sourceId()))));
        }
        if (query.productId() != null) {
            filters.add(Query.of(builder -> builder.bool(bool -> bool
                    .should(should -> should.term(term -> term.field("productId").value(query.productId())))
                    .should(should -> should.bool(none -> none.mustNot(mustNot -> mustNot
                            .exists(exists -> exists.field("productId")))))
                    .minimumShouldMatch("1"))));
        }
        return Query.of(builder -> builder.bool(bool -> bool.filter(filters)));
    }

    private KnowledgeSearchHit toHit(String id, Double score, JsonNode source,
            KnowledgeSearchRetriever retriever) {
        if (!id.equals(requiredText(source, "chunkId"))) {
            throw new IllegalStateException("Knowledge search document identity is invalid.");
        }
        return new KnowledgeSearchHit(requiredText(source, "sourceId"), requiredText(source, "versionId"),
                id, optionalText(source, "productId"), optionalInteger(source, "pageFrom"),
                optionalInteger(source, "pageTo"), requiredText(source, "contentHash"),
                requiredText(source, "content"), score == null ? 0 : score, retriever);
    }

    private String requiredText(JsonNode source, String field) {
        JsonNode value = source.path(field);
        if (!value.isTextual() || value.textValue().isBlank()) {
            throw new IllegalStateException("Knowledge search document is missing " + field + ".");
        }
        return value.textValue();
    }

    private String optionalText(JsonNode source, String field) {
        JsonNode value = source.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw new IllegalStateException("Knowledge search document has an invalid " + field + ".");
        }
        return value.textValue();
    }

    private Integer optionalInteger(JsonNode source, String field) {
        JsonNode value = source.get(field);
        return value == null || value.isNull() ? null
                : value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : invalidInteger(field);
    }

    private Integer invalidInteger(String field) {
        throw new IllegalStateException("Knowledge search document has an invalid " + field + ".");
    }
}
