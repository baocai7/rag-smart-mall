package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.TotalHitsRelation;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductSearchStoreTests {
    private final ElasticsearchClient client = mock(ElasticsearchClient.class);
    private final ElasticsearchProductSearchStore store = new ElasticsearchProductSearchStore(client);
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("product-search-test", 1, 2);
    private final ProductSearchQuery keywords = new ProductSearchQuery("耳机", null, null, null, null,
            false, 1, 20, List.of());

    @Test
    void dimensionMismatchFailsBeforeContactingElasticsearch() {
        var query = new ProductSearchQuery("", null, null, null, null, false, 1, 20, List.of(0.1));
        assertThatThrownBy(() -> store.search(contract, query)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client);
    }

    @Test
    void transportFailureIsSanitizedAndNeverBecomesAnEmptySuccess() throws Exception {
        when(client.search(any(SearchRequest.class), eq(JsonNode.class)))
                .thenThrow(new IOException("private upstream response"));
        assertUnavailable();
    }

    @Test
    void timedOutAndPartiallyFailedSearchesNeverBecomeSuccessfulPages() throws Exception {
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(response(true, 0));
        assertUnavailable();
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(response(false, 1));
        assertUnavailable();
    }

    @Test
    void missingHitSourceIsRejectedInsteadOfSilentlyShrinkingResults() throws Exception {
        var missingSource = SearchResponse.<JsonNode>of(response -> response.took(1).timedOut(false)
                .shards(shards -> shards.total(1).successful(1).failed(0))
                .hits(hits -> hits.total(total -> total.value(1).relation(TotalHitsRelation.Eq))
                        .hits(hit -> hit.index("test").id("1").score(1.0))));
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(missingSource);
        assertUnavailable();
    }

    @Test
    void malformedProjectionCannotLeakAsAClientValidationFailure() throws Exception {
        JsonNode invalidSource = new ObjectMapper().readTree("""
                {"productId":"1","title":"耳机","categoryId":"7","priceMin":99,"priceMax":99,
                 "stockAvailable":true,"status":"OFF_SALE","version":1}
                """);
        var corrupted = SearchResponse.<JsonNode>of(response -> response.took(1).timedOut(false)
                .shards(shards -> shards.total(1).successful(1).failed(0))
                .hits(hits -> hits.total(total -> total.value(1).relation(TotalHitsRelation.Eq))
                        .hits(hit -> hit.index("test").id("1").score(1.0).source(invalidSource))));
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(corrupted);
        assertUnavailable();
    }

    private SearchResponse<JsonNode> response(boolean timedOut, int failedShards) {
        return SearchResponse.of(response -> response.took(1).timedOut(timedOut)
                .shards(shards -> shards.total(1).successful(1 - failedShards).failed(failedShards))
                .hits(hits -> hits.total(total -> total.value(0).relation(TotalHitsRelation.Eq))
                        .hits(List.of())));
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> store.search(contract, keywords))
                .isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.")
                .hasNoCause();
    }
}
