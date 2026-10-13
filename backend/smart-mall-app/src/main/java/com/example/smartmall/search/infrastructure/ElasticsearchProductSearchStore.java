package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchStore;
import com.example.smartmall.search.domain.ProductSearchSort;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Reads the published product alias; it never falls back to MySQL. */
@Repository
public class ElasticsearchProductSearchStore implements ProductSearchStore {
    private final ElasticsearchClient client;

    public ElasticsearchProductSearchStore(ElasticsearchClient client) {
        this.client = client;
    }

    @Override
    public ProductSearchPage search(ProductSearchIndexContract contract, ProductSearchQuery query) {
        contract.requireProvisionable();
        if (!query.embedding().isEmpty() && query.embedding().size() != contract.embeddingDimensions()) {
            throw new IllegalArgumentException("Query vector dimension differs from the product index contract.");
        }
        Query filters = filters(query);
        try {
            var request = new co.elastic.clients.elasticsearch.core.SearchRequest.Builder()
                    .index(contract.readAlias()).from(query.offset()).size(query.pageSize())
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    .timeout("3s").trackTotalHits(total -> total.enabled(true))
                    .source(source -> source.filter(filter -> filter.includes("productId", "title", "brandName",
                            "categoryId", "priceMin", "priceMax", "stockAvailable", "status", "version")));
            if (query.sort() != ProductSearchSort.RELEVANCE) {
                request.sort(sort -> sort.field(field -> field.field("priceMin").order(
                        query.sort() == ProductSearchSort.PRICE_ASC ? SortOrder.Asc : SortOrder.Desc)));
            }
            request.sort(sort -> sort.score(score -> score.order(SortOrder.Desc)))
                    .sort(sort -> sort.field(field -> field.field("productId").order(SortOrder.Asc)));
            if (!query.embedding().isEmpty()) {
                request.knn(knn -> knn.field("embedding").queryVector(query.embedding().stream()
                        .map(Double::floatValue).toList()).k(ProductSearchQuery.VECTOR_CANDIDATE_WINDOW)
                        .numCandidates(300).filter(filters));
            } else {
                request.query(textQuery(query, filters));
            }
            var response = client.search(request.build(), JsonNode.class);
            if (response.timedOut() || response.shards().failed().longValue() > 0
                    || response.hits().total() == null) {
                throw new ProductSearchUnavailableException();
            }
            long total = response.hits().total().value();
            List<ProductSearchHit> hits = new ArrayList<>();
            for (var hit : response.hits().hits()) {
                if (hit.id() == null || hit.source() == null) {
                    throw new ProductSearchUnavailableException();
                }
                hits.add(toHit(hit.id(), hit.score(), hit.source()));
            }
            return new ProductSearchPage(hits, total, query.embedding().isEmpty(), query.page(), query.pageSize());
        } catch (IOException | RuntimeException exception) {
            throw new ProductSearchUnavailableException();
        }
    }

    private Query textQuery(ProductSearchQuery query, Query filters) {
        if (query.text().isBlank()) {
            return filters;
        }
        return Query.of(builder -> builder.bool(bool -> bool.must(must -> must.multiMatch(match -> match
                .query(query.text()).type(TextQueryType.BestFields)
                .fields("title^4", "subtitle^2", "sellingPoints^2", "description")))
                .filter(filters)));
    }

    private Query filters(ProductSearchQuery query) {
        List<Query> filters = new ArrayList<>();
        filters.add(Query.of(builder -> builder.term(term -> term.field("status").value("ON_SALE"))));
        if (query.categoryId() != null) {
            filters.add(Query.of(builder -> builder.term(term -> term.field("categoryPath")
                    .value(query.categoryId()))));
        }
        if (query.brandId() != null) {
            filters.add(Query.of(builder -> builder.term(term -> term.field("brandId")
                    .value(query.brandId()))));
        }
        if (query.brandName() != null) {
            filters.add(Query.of(builder -> builder.term(term -> term.field("brandName")
                    .value(query.brandName()))));
        }
        if (query.onlyInStock()) {
            filters.add(Query.of(builder -> builder.term(term -> term.field("stockAvailable").value(true))));
        }
        if (query.minPrice() != null || query.maxPrice() != null) {
            filters.add(Query.of(builder -> builder.range(range -> range.number(number -> number.field("priceMin")
                    .gte(query.minPrice() == null ? null : query.minPrice().doubleValue())
                    .lte(query.maxPrice() == null ? null : query.maxPrice().doubleValue())))));
        }
        return Query.of(builder -> builder.bool(bool -> bool.filter(filters)));
    }

    private ProductSearchHit toHit(String id, Double score, JsonNode source) {
        if (!id.equals(requiredText(source, "productId")) || !source.path("stockAvailable").isBoolean()
                || !source.path("version").isIntegralNumber() || !source.path("version").canConvertToLong()) {
            throw new IllegalStateException("Search document has an invalid projection identity.");
        }
        return new ProductSearchHit(id, requiredText(source, "title"), optionalText(source, "brandName"),
                optionalText(source, "categoryId"), decimal(source, "priceMin"), decimal(source, "priceMax"),
                source.path("stockAvailable").asBoolean(false), requiredText(source, "status"),
                source.path("version").longValue(), score == null ? 0 : score);
    }

    private String requiredText(JsonNode source, String field) {
        JsonNode value = source.path(field);
        if (!value.isTextual() || value.textValue().isBlank()) {
            throw new IllegalStateException("Search document is missing " + field + ".");
        }
        return value.textValue();
    }

    private String optionalText(JsonNode source, String field) {
        JsonNode value = source.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private BigDecimal decimal(JsonNode source, String field) {
        JsonNode value = source.get(field);
        if (value == null || !value.isNumber()) {
            throw new IllegalStateException("Search document has an invalid " + field + ".");
        }
        return value.decimalValue();
    }
}
