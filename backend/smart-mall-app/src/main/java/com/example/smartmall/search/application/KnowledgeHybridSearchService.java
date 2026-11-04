package com.example.smartmall.search.application;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult.Degradation;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.domain.KnowledgeSearchPage;
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
import com.example.smartmall.search.domain.KnowledgeSearchStore;
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Runs bounded BM25 and kNN retrieval in parallel; RRF and evidence policy stay separate. */
@Service
public class KnowledgeHybridSearchService {

    private final KnowledgeSearchStore store;
    private final KnowledgeRetrievalScopePort scope;
    private final EmbeddingClient embedding;
    private final ExecutorService executor;
    private final ProductSearchExecutionProperties properties;

    public KnowledgeHybridSearchService(KnowledgeSearchStore store, KnowledgeRetrievalScopePort scope,
            EmbeddingClient embedding,
            @Qualifier("productSearchExecutor") ExecutorService executor,
            ProductSearchExecutionProperties properties) {
        this.store = store;
        this.scope = scope;
        this.embedding = embedding;
        this.executor = executor;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeHybridSearchResult search(KnowledgeSearchIndexContract contract,
            KnowledgeHybridSearchQuery query) {
        return search(contract,query,KnowledgeRetrievalSettings.defaults());
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeHybridSearchResult search(KnowledgeSearchIndexContract contract,
            KnowledgeHybridSearchQuery query,KnowledgeRetrievalSettings settings) {
        if (contract == null || query == null || settings == null) {
            throw new IllegalArgumentException("Knowledge search contract and query are required.");
        }
        long started = System.nanoTime();
        List<String> activeVersionIds;
        try {
            activeVersionIds = List.copyOf(scope.findVerifiedActiveVersionIds(
                    query.sourceId(), query.productId(), 10_000));
        } catch (RuntimeException exception) {
            throw new KnowledgeSearchUnavailableException();
        }
        if (activeVersionIds.isEmpty()) {
            return new KnowledgeHybridSearchResult(List.of(), List.of(), 0, 0, 0, 0,
                    elapsed(started), null);
        }
        Future<TimedPage> keyword = null;
        Future<SemanticResult> semantic = null;
        var semanticStage = new AtomicReference<>(SemanticStage.EMBEDDING);
        var semanticStartedAt = new AtomicLong();
        try {
            keyword = submit(() -> {
                long routeStarted = System.nanoTime();
                return new TimedPage(store.search(contract,
                        query.keyword(activeVersionIds, settings.bm25TopK())), elapsed(routeStarted));
            });
            semantic = submit(() -> semanticSearch(contract, query, activeVersionIds,
                    semanticStage, semanticStartedAt,settings.knnTopK()));
            TimedPage keywordResult = await(keyword, deadline(started));
            KnowledgeSearchPage keywordPage = keywordResult.page();
            if (keywordPage.retriever() != KnowledgeSearchRetriever.BM25) {
                throw new KnowledgeSearchUnavailableException();
            }
            SemanticResult semanticResult;
            try {
                semanticResult = await(semantic, deadline(started));
            } catch (TimeoutException exception) {
                if (!semanticStage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.TIMED_OUT)) {
                    throw exception;
                }
                semantic.cancel(true);
                long routeStarted = semanticStartedAt.get();
                semanticResult = new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE,
                        elapsed(routeStarted == 0 ? started : routeStarted));
            }
            if (semanticResult.page() != null
                    && semanticResult.page().retriever()
                        != KnowledgeSearchRetriever.KNN) {
                throw new KnowledgeSearchUnavailableException();
            }
            return new KnowledgeHybridSearchResult(keywordPage.items(),
                    semanticResult.page() == null ? List.of() : semanticResult.page().items(),
                    keywordPage.total(), semanticResult.page() == null ? 0 : semanticResult.page().total(),
                    keywordResult.millis(), semanticResult.millis(), elapsed(started),
                    semanticResult.degradation());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new KnowledgeSearchUnavailableException();
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            if (exception instanceof KnowledgeSearchUnavailableException unavailable) {
                throw unavailable;
            }
            throw new KnowledgeSearchUnavailableException();
        } finally {
            if (keyword != null) {
                keyword.cancel(true);
            }
            if (semantic != null) {
                semantic.cancel(true);
            }
        }
    }

    private SemanticResult semanticSearch(KnowledgeSearchIndexContract contract,
            KnowledgeHybridSearchQuery query, List<String> activeVersionIds,
            AtomicReference<SemanticStage> stage, AtomicLong startedAt,int knnTopK) {
        long started = System.nanoTime();
        startedAt.set(started);
        List<EmbeddingVector> vectors;
        KnowledgeSearchQuery vectorQuery;
        try {
            vectors = embedding.embed(List.of(query.text()));
            if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null
                    || vectors.getFirst().index() != 0) {
                throw new IllegalStateException("Invalid embedding result batch.");
            }
            if (vectors.getFirst().values().size() != contract.embeddingDimensions()) {
                return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(started));
            }
            vectorQuery = query.vector(vectors.getFirst().values(), activeVersionIds, knnTopK);
        } catch (EmbeddingQuotaExhaustedException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_QUOTA_EXHAUSTED, elapsed(started));
        } catch (EmbeddingDimensionMismatchException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_DIMENSION_MISMATCH, elapsed(started));
        } catch (RuntimeException exception) {
            return new SemanticResult(null, Degradation.EMBEDDING_UNAVAILABLE, elapsed(started));
        }
        if (Thread.currentThread().isInterrupted()
                || !stage.compareAndSet(SemanticStage.EMBEDDING, SemanticStage.VECTOR_SEARCH)) {
            throw new KnowledgeSearchUnavailableException();
        }
        KnowledgeSearchPage page = store.search(contract, vectorQuery);
        return new SemanticResult(page, null, elapsed(started));
    }

    private long deadline(long started) {
        return started + properties.timeout().toNanos();
    }

    private <T> Future<T> submit(Callable<T> operation) {
        var callerContext = MDC.getCopyOfContextMap();
        return executor.submit(() -> {
            var previous = MDC.getCopyOfContextMap();
            try {
                if (callerContext == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(callerContext);
                }
                return operation.call();
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        });
    }

    private <T> T await(Future<T> future, long deadline)
            throws ExecutionException, InterruptedException, TimeoutException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw new TimeoutException();
        }
        return future.get(remaining, TimeUnit.NANOSECONDS);
    }

    private static long elapsed(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private record SemanticResult(KnowledgeSearchPage page, Degradation degradation, long millis) { }

    private record TimedPage(KnowledgeSearchPage page, long millis) { }

    private enum SemanticStage { EMBEDDING, VECTOR_SEARCH, TIMED_OUT }
}
