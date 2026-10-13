package com.example.smartmall.search.application;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.search.domain.HybridProductSearchQuery;
import com.example.smartmall.search.domain.HybridProductSearchResult;
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
import com.example.smartmall.search.domain.HybridSearchRanker;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.domain.ProductSearchStore;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import java.util.HashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Parallel retrieval with one deadline; no database transaction, index creation or alias publication. */
@Service
public class HybridProductSearchService {
    private final ProductSearchStore store;
    private final EmbeddingClient embedding;
    private final ExecutorService executor;
    private final ProductSearchExecutionProperties properties;

    public HybridProductSearchService(ProductSearchStore store, EmbeddingClient embedding,
            @Qualifier("productSearchExecutor") ExecutorService executor,
            ProductSearchExecutionProperties properties) {
        this.store = store;
        this.embedding = embedding;
        this.executor = executor;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.NEVER)
    public ProductSearchPage searchKeywords(ProductSearchIndexContract contract,
            com.example.smartmall.search.domain.ProductSearchQuery query) {
        contract.requireProvisionable();
        if (!query.embedding().isEmpty()) { throw new IllegalArgumentException("Keyword mode requires text only."); }
        Future<ProductSearchPage> task = null;
        long deadline = System.nanoTime() + properties.timeout().toNanos();
        try {
            task = submit(() -> store.search(contract, query));
            return await(task, deadline);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ProductSearchUnavailableException();
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            throw new ProductSearchUnavailableException();
        } finally {
            if (task != null) { task.cancel(true); }
        }
    }

    @Transactional(propagation = Propagation.NEVER)
    public HybridProductSearchResult searchKeywordOnly(ProductSearchIndexContract contract,
            HybridProductSearchQuery query) {
        long start = System.nanoTime();
        var page = searchKeywords(contract, query.keywordCandidates());
        return fuse(query, new TimedPage(page, elapsed(start)),
                new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, 0), elapsed(start));
    }

    @Transactional(propagation = Propagation.NEVER)
    public HybridProductSearchResult search(ProductSearchIndexContract contract, HybridProductSearchQuery query) {
        contract.requireProvisionable();
        long start = System.nanoTime();
        long deadline = start + properties.timeout().toNanos();
        Future<TimedPage> keyword = null;
        Future<SemanticResult> semantic = null;
        var semanticStage = new AtomicReference<>(SemanticStage.EMBEDDING);
        try {
            keyword = submit(() -> {
                long routeStart = System.nanoTime();
                return new TimedPage(store.search(contract, query.keywordCandidates()), elapsed(routeStart));
            });
            semantic = submit(() -> semanticSearch(contract, query, semanticStage));
            var first = await(keyword, deadline);
            SemanticResult second;
            try { second = await(semantic, deadline); }
            catch (TimeoutException exception) {
                if (!semanticStage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.TIMED_OUT)) {
                    throw exception;
                }
                semantic.cancel(true);
                second = new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(start));
            }
            return fuse(query, first, second, elapsed(start));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ProductSearchUnavailableException();
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            // Neither the exception cause nor query/provider content crosses this boundary.
            throw new ProductSearchUnavailableException();
        } finally {
            if (keyword != null) { keyword.cancel(true); }
            if (semantic != null) { semantic.cancel(true); }
        }
    }

    private SemanticResult semanticSearch(ProductSearchIndexContract contract, HybridProductSearchQuery query,
            AtomicReference<SemanticStage> stage) {
        long start = System.nanoTime();
        com.example.smartmall.search.domain.ProductSearchQuery vectorQuery;
        try {
            var vectors = embedding.embed(List.of(query.text()));
            if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null
                    || vectors.getFirst().index() != 0) {
                throw new IllegalStateException("Invalid query embedding batch.");
            }
            if (vectors.getFirst().values().size() != contract.embeddingDimensions()) {
                return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(start));
            }
            vectorQuery = query.vectorCandidates(vectors.getFirst().values());
        } catch (EmbeddingQuotaExhaustedException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_QUOTA_EXHAUSTED, elapsed(start));
        } catch (EmbeddingDimensionMismatchException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(start));
        } catch (RuntimeException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(start));
        }
        // ES failures are search failures, not embedding failures and not successful empty pages.
        if (Thread.currentThread().isInterrupted()
                || !stage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.VECTOR_SEARCH)) {
            throw new ProductSearchUnavailableException();
        }
        return new SemanticResult(store.search(contract, vectorQuery), null, elapsed(start));
    }

    private HybridProductSearchResult fuse(HybridProductSearchQuery query, TimedPage keyword,
            SemanticResult semantic, long totalMillis) {
        List<ProductSearchHit> vectors = semantic.page() == null ? List.of() : semantic.page().items();
        List<HybridSearchRanker.FusedHit> fused = HybridSearchRanker.fuse(ranked(keyword.page().items()),
                ranked(vectors), HybridSearchRanker.DEFAULT_RRF_K, 100);
        Map<String, ProductSearchHit> projections = new HashMap<>();
        keyword.page().items().forEach(hit -> projections.put(hit.productId(), hit));
        vectors.forEach(hit -> projections.merge(hit.productId(), hit,
                (first, second) -> first.version() >= second.version() ? first : second));
        int offset = (query.page() - 1) * query.pageSize();
        Comparator<HybridProductSearchResult.Hit> relevance = Comparator
                .comparingDouble(HybridProductSearchResult.Hit::rrfScore).reversed()
                .thenComparing(hit -> hit.product().productId());
        Comparator<HybridProductSearchResult.Hit> ordering = switch (query.sort()) {
            case RELEVANCE -> relevance;
            case PRICE_ASC -> Comparator.comparing((HybridProductSearchResult.Hit hit) -> hit.product().priceMin())
                    .thenComparing(relevance);
            case PRICE_DESC -> Comparator.comparing((HybridProductSearchResult.Hit hit) -> hit.product().priceMin())
                    .reversed().thenComparing(relevance);
        };
        var items = fused.stream()
                .map(hit -> new HybridProductSearchResult.Hit(projections.get(hit.documentId()),
                        hit.rrfScore(), hit.contributions()))
                .sorted(ordering).skip(offset).limit(query.pageSize()).toList();
        return new HybridProductSearchResult(items, fused.size(), keyword.page().total(), query.page(),
                query.pageSize(), semantic.degradation() == null ? HybridProductSearchResult.Mode.HYBRID
                        : HybridProductSearchResult.Mode.BM25_FALLBACK,
                semantic.degradation(), keyword.millis(), semantic.millis(), totalMillis);
    }

    private List<HybridSearchRanker.RankedHit> ranked(List<ProductSearchHit> hits) {
        return hits.stream().map(hit -> new HybridSearchRanker.RankedHit(hit.productId(), hit.score())).toList();
    }

    private <T> Future<T> submit(Callable<T> operation) {
        var callerContext = MDC.getCopyOfContextMap();
        return executor.submit(() -> {
            var previous = MDC.getCopyOfContextMap();
            try {
                if (callerContext == null) { MDC.clear(); } else { MDC.setContextMap(callerContext); }
                return operation.call();
            } finally {
                if (previous == null) { MDC.clear(); } else { MDC.setContextMap(previous); }
            }
        });
    }

    private <T> T await(Future<T> future, long deadline)
            throws ExecutionException, InterruptedException, TimeoutException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) { throw new TimeoutException(); }
        return future.get(remaining, TimeUnit.NANOSECONDS);
    }

    private static long elapsed(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    private record TimedPage(ProductSearchPage page, long millis) { }
    private record SemanticResult(ProductSearchPage page, Degradation degradation, long millis) { }
    private enum SemanticStage { EMBEDDING, VECTOR_SEARCH, TIMED_OUT }
}
