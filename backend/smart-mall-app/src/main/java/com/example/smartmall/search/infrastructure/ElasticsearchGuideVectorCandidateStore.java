package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.example.smartmall.search.domain.GuideCandidateCriteria;
import com.example.smartmall.search.domain.GuideVectorCandidateStore;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class ElasticsearchGuideVectorCandidateStore implements GuideVectorCandidateStore {
    private final ElasticsearchClient client;
    public ElasticsearchGuideVectorCandidateStore(ElasticsearchClient client) { this.client = client; }

    @Override
    public List<ProductSearchHit> search(ProductSearchIndexContract contract, GuideCandidateCriteria criteria,
            List<Double> vector) {
        contract.requireProvisionable();
        // Reuse finite/non-zero float32 validation, in addition to the locked dimension.
        var validated = new ProductSearchQuery("", null, null, null, null, false, 1, 100, vector);
        if (validated.embedding().size() != contract.embeddingDimensions()) {
            throw new IllegalArgumentException("Guide query dimension differs from the index contract.");
        }
        List<Query> filters = new ArrayList<>();
        filters.add(term("status", "ON_SALE"));
        if (criteria.categoryId() != null) filters.add(term("categoryId", criteria.categoryId()));
        if (criteria.onlyInStock()) filters.add(Query.of(q -> q.term(t -> t.field("stockAvailable").value(true))));
        List<Query> sku = new ArrayList<>();
        if (criteria.budgetMin() != null || criteria.budgetMax() != null) {
            sku.add(Query.of(q -> q.range(r -> r.number(n -> n.field("skuSummaries.price")
                    .gte(criteria.budgetMin() == null ? null : criteria.budgetMin().doubleValue())
                    .lte(criteria.budgetMax() == null ? null : criteria.budgetMax().doubleValue())))));
        }
        criteria.specs().forEach((key, value) -> sku.add(term("skuSummaries.specs." + key, value)));
        if (!sku.isEmpty()) filters.add(Query.of(q -> q.nested(n -> n.path("skuSummaries")
                .query(nq -> nq.bool(b -> b.filter(sku))))));
        Query prefilter = Query.of(q -> q.bool(b -> b.filter(filters)
                .mustNot(criteria.excludeBrands().stream().map(brand -> term("brandName", brand)).toList())));
        try {
            var response = client.search(r -> r.index(contract.readAlias()).size(100)
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    .timeout("3s").trackTotalHits(t -> t.enabled(true))
                    .source(s -> s.filter(f -> f.includes("productId", "title", "brandName", "categoryId",
                            "priceMin", "priceMax", "stockAvailable", "status", "version")))
                    .sort(s -> s.score(v -> v.order(SortOrder.Desc)))
                    .sort(s -> s.field(v -> v.field("productId").order(SortOrder.Asc)))
                    .knn(k -> k.field("embedding").queryVector(vector.stream().map(Double::floatValue).toList())
                            .k(100).numCandidates(300).filter(prefilter)), JsonNode.class);
            if (response.timedOut() || response.shards().failed().longValue() > 0 || response.hits().total() == null) {
                throw new ProductSearchUnavailableException();
            }
            List<ProductSearchHit> hits = new ArrayList<>();
            for (var hit : response.hits().hits()) {
                JsonNode s = hit.source();
                if (s == null || hit.id() == null || !hit.id().equals(s.path("productId").asText())
                        || !s.path("stockAvailable").isBoolean() || !s.path("version").isIntegralNumber()
                        || !s.path("version").canConvertToLong() || !s.path("priceMin").isNumber()
                        || !s.path("priceMax").isNumber()) throw new ProductSearchUnavailableException();
                hits.add(new ProductSearchHit(hit.id(), s.path("title").asText(), s.path("brandName").asText(),
                        s.path("categoryId").asText(), s.path("priceMin").decimalValue(), s.path("priceMax").decimalValue(),
                        s.path("stockAvailable").booleanValue(), s.path("status").asText(), s.path("version").longValue(),
                        hit.score() == null ? 0 : hit.score()));
            }
            return List.copyOf(hits);
        } catch (IOException | RuntimeException ex) {
            throw new ProductSearchUnavailableException();
        }
    }

    private Query term(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(value)));
    }
}
