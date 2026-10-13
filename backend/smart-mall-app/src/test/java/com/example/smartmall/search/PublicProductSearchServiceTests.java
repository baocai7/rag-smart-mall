package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.PublicProductCard;
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
import com.example.smartmall.search.application.HybridProductSearchService;
import com.example.smartmall.search.application.PublicProductSearchCriteria;
import com.example.smartmall.search.application.PublicProductSearchService;
import com.example.smartmall.search.domain.HybridProductSearchResult;
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class PublicProductSearchServiceTests {
    private final HybridProductSearchService retrieval = mock(HybridProductSearchService.class);
    private final ProductSearchIndexProvisioner contracts = mock(ProductSearchIndexProvisioner.class);
    private final PublicProductCardQueryService cards = mock(PublicProductCardQueryService.class);
    private final PublicSearchRateLimiter rateLimiter = mock(PublicSearchRateLimiter.class);
    private final PublicProductSearchTelemetryRecorder telemetry = mock(PublicProductSearchTelemetryRecorder.class);
    private final PublicProductSearchService service = new PublicProductSearchService(retrieval, contracts, cards,
            new PublicProductSearchProperties(false), rateLimiter, telemetry);
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("test", 1, 2);

    @Test
    void validatesBeforeRateLimitAndPassesRemoteAddressToLimiter() {
        var limiter = mock(PublicSearchRateLimiter.class);
        var guarded = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(false), limiter, telemetry);
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("1")), 1, true, 1, 20));
        when(cards.findByIds(List.of(1L))).thenReturn(List.of(card("1")));
        guarded.search(criteria("耳机", null, null, null, null), "203.0.113.4");
        verify(limiter).checkAllowed("203.0.113.4");
    }

    @Test
    void invalidRequestDoesNotConsumeSearchRateLimit() {
        var limiter = mock(PublicSearchRateLimiter.class);
        var guarded = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(false), limiter, telemetry);
        assertThatThrownBy(() -> guarded.search(criteria(" ", null, null, null, null), "203.0.113.4"))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(limiter);
    }

    @Test
    void defaultUsesBoundedKeywordModeAndEnrichesOnlyEsSelectedIdsWithoutChangingOrder() {
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("2"), hit("1")), 2, true, 1, 20));
        when(cards.findByIds(List.of(2L, 1L))).thenReturn(List.of(card("1"), card("2")));
        var result = service.search(criteria("耳机", "1", "20", "price_asc", null), "127.0.0.1");
        assertThat(result.mode()).isEqualTo("BM25");
        assertThat(result.degraded()).isFalse();
        assertThat(result.items()).extracting(item -> item.card().id()).containsExactly("2", "1");
        assertThat(result.items().getFirst().priceHint()).isEqualByComparingTo("99.00");
        var query = ArgumentCaptor.forClass(ProductSearchQuery.class);
        verify(retrieval).searchKeywords(any(), query.capture());
        assertThat(query.getValue().brandName()).isEqualTo("品牌");
        assertThat(query.getValue().sort().name()).isEqualTo("PRICE_ASC");
        verify(contracts, org.mockito.Mockito.never()).provision();
        verify(contracts, org.mockito.Mockito.never()).switchReadAlias(any());
    }

    @Test
    void explicitHybridWhileDisabledCallsOnlyTheKeywordFallbackAndMarksItDegraded() {
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.searchKeywordOnly(any(), any())).thenReturn(new HybridProductSearchResult(List.of(),
                0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK,
                Degradation.EMBEDDING_UNAVAILABLE, 1, 0, 1));
        var result = service.search(criteria("耳机", "1", "20", null, "hybrid"), "127.0.0.1");
        assertThat(result.mode()).isEqualTo("BM25_FALLBACK");
        assertThat(result.degraded()).isTrue();
        assertThat(result.totalIsExact()).isFalse();
        verify(retrieval, org.mockito.Mockito.never()).search(any(), any());
    }

    @Test
    void enabledHybridSelectsSemanticOrchestrationAndPreservesDegradationReason() {
        var enabled = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(true), rateLimiter, telemetry);
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.search(any(), any())).thenReturn(new HybridProductSearchResult(List.of(),
                0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK,
                Degradation.EMBEDDING_QUOTA_EXHAUSTED, 1, 1, 2));
        var result = enabled.search(criteria("耳机", null, null, null, null), "127.0.0.1");
        assertThat(result.degradationReason()).isEqualTo("EMBEDDING_QUOTA_EXHAUSTED");
        assertThat(result.mode()).isEqualTo("BM25_FALLBACK");
    }

    @Test
    void staleEsIdsAreRemovedWithoutFabricatingAnExactTotalOrPaddingFromCatalog() {
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("2"), hit("1")), 2, true, 1, 20));
        when(cards.findByIds(List.of(2L, 1L))).thenReturn(List.of(card("1")));
        var result = service.search(criteria("耳机", null, null, null, null), "127.0.0.1");
        assertThat(result.items()).extracting(item -> item.card().id()).containsExactly("1");
        assertThat(result.total()).isEqualTo(2);
        assertThat(result.totalIsExact()).isFalse();
        assertThat(result.indexStale()).isTrue();
    }

    @Test
    void dependencyFailureIsSanitizedAndNeverReachesCatalogEnrichment() {
        when(contracts.configuredContract()).thenReturn(contract);
        when(retrieval.searchKeywords(any(), any())).thenThrow(new IllegalStateException("SECRET upstream"));
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "127.0.0.1"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause()
                .hasMessage("Product search is temporarily unavailable.");
        verifyNoInteractions(cards);
    }

    @ParameterizedTest
    @CsvSource({"0,20,relevance,bm25", "1,101,relevance,bm25", "101,100,relevance,bm25",
            "6,20,relevance,hybrid", "1,20,_script,bm25", "1,20,relevance,unknown"})
    void invalidFiltersAreRejectedBeforeDependencies(String page, String size, String sort, String mode) {
        assertThatThrownBy(() -> service.search(criteria("耳机", page, size, sort, mode), "127.0.0.1"))
                .isInstanceOf(ApiException.class).satisfies(exception ->
                        assertThat(((ApiException) exception).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(retrieval, contracts, cards);
    }

    @Test
    void emptyQueryInvalidAmountsAndOffSaleAccessAreValidationErrors() {
        assertThatThrownBy(() -> service.search(criteria(" ", null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.search(new PublicProductSearchCriteria("耳机", null, null,
                "1e3", null, null, null, null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.search(new PublicProductSearchCriteria("耳机", null, null,
                null, null, "false", null, null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        verifyNoInteractions(retrieval, contracts, cards);
    }

    private static PublicProductSearchCriteria criteria(String q, String page, String size, String sort, String mode) {
        return new PublicProductSearchCriteria(q, null, "品牌", null, null, "true", "false", sort, page, size, mode);
    }

    @Test
    void rateRejectionAndRedisFailureNeverReachEsOrCatalog() {
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3))
                .when(rateLimiter).checkAllowed("203.0.113.4");
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "203.0.113.4"))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        org.mockito.Mockito.doThrow(new ProductSearchUnavailableException())
                .when(rateLimiter).checkAllowed("203.0.113.5");
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "203.0.113.5"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause();
        verifyNoInteractions(retrieval, contracts, cards);
    }

    private static ProductSearchHit hit(String id) {
        return new ProductSearchHit(id, "耳机", "品牌", "7", new BigDecimal("99"), new BigDecimal("99"),
                true, "ON_SALE", 1, 1);
    }

    private static PublicProductCard card(String id) {
        return new PublicProductCard(id, "耳机", "品牌", "", "7", "音频", "副标题", null);
    }
}
