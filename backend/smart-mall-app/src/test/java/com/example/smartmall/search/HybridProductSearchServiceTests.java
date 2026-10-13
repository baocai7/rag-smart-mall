package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.HybridProductSearchService;
import com.example.smartmall.search.domain.HybridProductSearchQuery;
import com.example.smartmall.search.domain.HybridProductSearchResult;
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchSort;
import com.example.smartmall.search.domain.ProductSearchStore;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionConfiguration;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.MDC;

class HybridProductSearchServiceTests {
    private final ProductSearchStore store = mock(ProductSearchStore.class);
    private final EmbeddingClient embedding = mock(EmbeddingClient.class);
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("test", 1, 2);
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final ProductSearchExecutionProperties properties =
            new ProductSearchExecutionProperties(Duration.ofSeconds(2), 2, 2);
    private final HybridProductSearchService service =
            new HybridProductSearchService(store, embedding, executor, properties);

    @AfterEach
    void close() throws Exception {
        Thread.interrupted();
        executor.shutdownNow();
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
        MDC.clear();
        Thread.interrupted();
    }

    @Test
    void runsKeywordAndSemanticRoutesConcurrentlyWithIdenticalFiltersAndFusesByRank() throws Exception {
        var keywordStarted = new CountDownLatch(1);
        var embeddingStarted = new CountDownLatch(1);
        when(embedding.embed(List.of("耳机"))).thenAnswer(invocation -> {
            embeddingStarted.countDown();
            assertThat(keywordStarted.await(1, TimeUnit.SECONDS)).isTrue();
            return List.of(new EmbeddingVector(0, List.of(0.9, 0.1)));
        });
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            assertThat(query.categoryId()).isEqualTo("7");
            assertThat(query.brandId()).isEqualTo("9");
            assertThat(query.minPrice()).isEqualByComparingTo("50");
            assertThat(query.maxPrice()).isEqualByComparingTo("120");
            assertThat(query.onlyInStock()).isTrue();
            assertThat(query.page()).isEqualTo(1);
            assertThat(query.pageSize()).isEqualTo(100);
            if (!query.text().isEmpty()) {
                keywordStarted.countDown();
                assertThat(embeddingStarted.await(1, TimeUnit.SECONDS)).isTrue();
                return page(List.of(hit("100", 1, 900), hit("101", 1, 800)), 400, true);
            }
            assertThat(query.embedding()).containsExactly(0.9, 0.1);
            return page(List.of(hit("101", 2, 0.99), hit("102", 1, 0.98)), 2, false);
        });
        var result = service.search(contract, query(1, 20));
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.HYBRID);
        assertThat(result.degradation()).isNull();
        assertThat(result.items()).extracting(item -> item.product().productId()).containsExactly("101", "100", "102");
        assertThat(result.items().getFirst().product().version()).isEqualTo(2);
        assertThat(result.items().getFirst().rrfScore()).isEqualTo(1.0 / 62 + 1.0 / 61);
        assertThat(result.items().getFirst().contributions()).extracting(item -> item.retriever())
                .containsExactly("BM25", "KNN");
        assertThat(result.bm25Total()).isEqualTo(400);
        assertThat(result.candidateTotal()).isEqualTo(3);
        assertThat(result.totalIsExact()).isFalse();
    }

    @Test
    void pagesTheSameCandidateWindowAfterFusionRatherThanPagingEachRetriever() {
        stubEmbedding();
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            return page(List.of(hit("100", 1, 3), hit("101", 1, 2), hit("102", 1, 1)),
                    query.text().isEmpty() ? 3 : 1000, !query.text().isEmpty());
        });
        var first = service.search(contract, query(1, 1));
        var second = service.search(contract, query(2, 1));
        assertThat(first.items().getFirst().product().productId()).isEqualTo("100");
        assertThat(second.items().getFirst().product().productId()).isEqualTo("101");
        assertThat(first.candidateTotal()).isEqualTo(second.candidateTotal()).isEqualTo(3);
        assertThat(first.hasNext()).isTrue();
        assertThat(service.search(contract, query(4, 1)).items()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(Degradation.class)
    void embeddingFailurePreservesKeywordSearchAndReportsSafeDegradation(Degradation reason) {
        RuntimeException failure = switch (reason) {
            case EMBEDDING_UNAVAILABLE -> new IllegalStateException("SECRET provider body");
            case EMBEDDING_QUOTA_EXHAUSTED -> new EmbeddingQuotaExhaustedException();
            case EMBEDDING_DIMENSION_MISMATCH -> new EmbeddingDimensionMismatchException("SECRET body");
        };
        when(embedding.embed(any())).thenThrow(failure);
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            assertThat(query.embedding()).isEmpty();
            return page(List.of(hit("100", 1, 8)), 1, true);
        });
        var result = service.search(contract, query(1, 20));
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        assertThat(result.degradation()).isEqualTo(reason);
        assertThat(result.items()).hasSize(1);
        assertThat(result.toString()).doesNotContain("SECRET");
    }

    @Test
    void rejectsMalformedAndMismatchedVectorsBeforeKnnWhileRetainingKeywordHits() {
        when(store.search(any(), any())).thenAnswer(invocation -> {
            assertThat(((ProductSearchQuery) invocation.getArgument(1)).embedding()).isEmpty();
            return page(List.of(), 0, true);
        });
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(1.0))));
        assertThat(service.search(contract, query(1, 20)).degradation())
                .isEqualTo(Degradation.EMBEDDING_DIMENSION_MISMATCH);
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.0, 0.0))));
        assertThat(service.search(contract, query(1, 20)).degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(1, List.of(0.9, 0.1))));
        assertThat(service.search(contract, query(1, 20)).degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
    }

    @Test
    void esFailureInEitherRouteIsUnavailableAndNeverSuccessfulPartialResults() {
        stubEmbedding();
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            if (query.text().isEmpty()) { throw new IllegalStateException("SECRET ES body"); }
            return page(List.of(hit("100", 1, 2)), 1, true);
        });
        assertUnavailable(() -> service.search(contract, query(1, 20)));
        doThrow(new IllegalStateException("SECRET transport")).when(store).search(any(), any());
        assertUnavailable(() -> service.search(contract, query(1, 20)));
    }

    @Test
    void embeddingDeadlinePreservesBm25AndCancelsTheOutstandingTask() throws Exception {
        var started = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);
        when(store.search(any(), any())).thenReturn(page(List.of(), 0, true));
        when(embedding.embed(any())).thenAnswer(invocation -> {
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException exception) { cancelled.countDown(); throw exception; }
            return List.of();
        });
        var limited = new HybridProductSearchService(store, embedding, executor,
                new ProductSearchExecutionProperties(Duration.ofMillis(200), 2, 2));
        var result = limited.search(contract, query(1, 20));
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        assertThat(started.getCount()).isZero();
        assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void vectorEsDeadlineIsUnavailableInsteadOfBeingMistakenForEmbeddingFailure() throws Exception {
        stubEmbedding();
        var started = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            if (query.embedding().isEmpty()) { return page(List.of(), 0, true); }
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException exception) { cancelled.countDown(); throw exception; }
            return page(List.of(), 0, false);
        });
        var limited = new HybridProductSearchService(store, embedding, executor,
                new ProductSearchExecutionProperties(Duration.ofMillis(200), 2, 2));
        assertUnavailable(() -> limited.search(contract, query(1, 20)));
        assertThat(started.getCount()).isZero();
        assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void boundedPoolRejectsOverloadWithoutRunningDependenciesOnTheCaller() throws Exception {
        var configured = new ProductSearchExecutionProperties(Duration.ofSeconds(1), 2, 0);
        ExecutorService bounded = new ProductSearchExecutionConfiguration().productSearchExecutor(configured);
        var occupied = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        try {
            for (int i = 0; i < 2; i++) {
                bounded.submit(() -> { occupied.countDown(); release.await(); return null; });
            }
            assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
            var overloaded = new HybridProductSearchService(store, embedding, bounded, configured);
            assertUnavailable(() -> overloaded.search(contract, query(1, 20)));
            verifyNoInteractions(store, embedding);
        } finally {
            release.countDown();
            bounded.shutdownNow();
            assertThat(bounded.awaitTermination(1, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void interruptIsPreservedAndFailureHasNoUpstreamCause() {
        stubEmbedding();
        when(store.search(any(), any())).thenReturn(page(List.of(), 0, true));
        Thread.currentThread().interrupt();
        assertUnavailable(() -> service.search(contract, query(1, 20)));
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void propagatesTraceContextAndClearsItFromPooledThreads() throws Exception {
        stubEmbedding();
        var workerTrace = new AtomicReference<String>();
        when(store.search(any(), any())).thenAnswer(invocation -> {
            workerTrace.set(MDC.get("traceId"));
            return page(List.of(), 0, true);
        });
        MDC.put("traceId", "safe-trace");
        service.search(contract, query(1, 20));
        assertThat(workerTrace.get()).isEqualTo("safe-trace");
        assertThat(executor.submit(() -> MDC.get("traceId")).get(1, TimeUnit.SECONDS)).isNull();
        assertThat(MDC.get("traceId")).isEqualTo("safe-trace");
    }

    @Test
    void priceSortingIsAppliedToTheFusedWindowBeforePagingAndKeepsRankContributions() {
        stubEmbedding();
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery retriever = invocation.getArgument(1);
            assertThat(retriever.sort()).isEqualTo(ProductSearchSort.RELEVANCE);
            return page(List.of(pricedHit("100", 1, 3, "120"), pricedHit("101", 1, 2, "50"),
                    pricedHit("102", 1, 1, "50")), 3, retriever.embedding().isEmpty());
        });
        var first = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        var second = service.search(contract, pricedQuery(2, 1, ProductSearchSort.PRICE_ASC));
        var descending = service.search(contract, pricedQuery(1, 20, ProductSearchSort.PRICE_DESC));
        assertThat(first.items().getFirst().product().productId()).isEqualTo("101");
        assertThat(second.items().getFirst().product().productId()).isEqualTo("102");
        assertThat(first.items().getFirst().contributions()).hasSize(2);
        assertThat(first.candidateTotal()).isEqualTo(3).isEqualTo(second.candidateTotal());
        assertThat(first.hasNext()).isTrue();
        assertThat(descending.items()).extracting(item -> item.product().productId())
                .containsExactly("100", "101", "102");
        assertThat(service.search(contract, query(1, 20)).items()).extracting(item -> item.product().productId())
                .containsExactly("100", "101", "102");
    }

    @Test
    void priceFallbackKeepsTheSameBoundedCandidateScopeAndUsesTheNewestDuplicateProjection() {
        when(embedding.embed(any())).thenThrow(new EmbeddingQuotaExhaustedException());
        when(store.search(any(), any())).thenReturn(page(List.of(pricedHit("100", 1, 3, "120"),
                pricedHit("101", 1, 2, "50")), 400, true));
        var fallback = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        assertThat(fallback.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        assertThat(fallback.items().getFirst().product().productId()).isEqualTo("101");
        assertThat(fallback.bm25Total()).isEqualTo(400);
        assertThat(fallback.candidateTotal()).isEqualTo(2);
        assertThat(fallback.totalIsExact()).isFalse();

        stubEmbedding();
        when(store.search(any(), any())).thenAnswer(invocation -> {
            ProductSearchQuery query = invocation.getArgument(1);
            return query.embedding().isEmpty()
                    ? page(List.of(pricedHit("100", 1, 3, "120"), pricedHit("101", 1, 2, "80")), 2, true)
                    : page(List.of(pricedHit("100", 2, 1, "60")), 1, false);
        });
        var hybrid = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        assertThat(hybrid.items().getFirst().product().productId()).isEqualTo("100");
        assertThat(hybrid.items().getFirst().product().version()).isEqualTo(2);
        assertThat(hybrid.items().getFirst().product().priceMin()).isEqualByComparingTo("60");
    }

    @Test
    void keywordAndDisabledHybridEntryPointsNeverCallEmbedding() {
        when(store.search(any(), any())).thenReturn(page(List.of(hit("100", 1, 1)), 1, true));
        var keywords = service.searchKeywords(contract, query(1, 20).keywordCandidates());
        assertThat(keywords.total()).isEqualTo(1);
        var fallback = service.searchKeywordOnly(contract, query(1, 20));
        assertThat(fallback.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        assertThat(fallback.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        verifyNoInteractions(embedding);
    }

    @Test
    void validatesQueryAndDimensionGateBeforeAnyDependencyCalls() {
        assertThatThrownBy(() -> query(6, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HybridProductSearchQuery(" ", null, null, null, null, false, 1, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(new ProductSearchIndexContract("test", 1, null), query(1, 20)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(store, embedding);
    }

    private void stubEmbedding() {
        doReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1)))).when(embedding).embed(any());
    }

    private static void assertUnavailable(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.").hasNoCause();
    }

    private static HybridProductSearchQuery query(int page, int size) {
        return new HybridProductSearchQuery(" 耳机 ", " 7 ", "9", new BigDecimal("50"),
                new BigDecimal("120"), true, page, size);
    }

    private static ProductSearchHit hit(String id, long version, double score) {
        return pricedHit(id, version, score, "99");
    }

    private static ProductSearchHit pricedHit(String id, long version, double score, String price) {
        return new ProductSearchHit(id, "耳机", "品牌", "7", new BigDecimal(price),
                new BigDecimal(price), true, "ON_SALE", version, score);
    }

    private static HybridProductSearchQuery pricedQuery(int page, int size, ProductSearchSort sort) {
        return new HybridProductSearchQuery("耳机", "7", "9", new BigDecimal("50"),
                new BigDecimal("120"), true, page, size, sort);
    }

    private static ProductSearchPage page(List<ProductSearchHit> hits, long total, boolean exact) {
        return new ProductSearchPage(hits, total, exact, 1, 100);
    }
}
