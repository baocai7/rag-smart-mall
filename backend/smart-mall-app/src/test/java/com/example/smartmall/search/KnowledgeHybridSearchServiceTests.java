package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.KnowledgeHybridSearchService;
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult.Degradation;
import com.example.smartmall.search.domain.KnowledgeSearchHit;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.domain.KnowledgeSearchPage;
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
import com.example.smartmall.search.domain.KnowledgeSearchStore;
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class KnowledgeHybridSearchServiceTests {

    private final KnowledgeSearchStore store = mock(KnowledgeSearchStore.class);
    private final KnowledgeRetrievalScopePort scope = mock(KnowledgeRetrievalScopePort.class);
    private final com.example.smartmall.embedding.domain.EmbeddingClient embedding = mock(
            com.example.smartmall.embedding.domain.EmbeddingClient.class);
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");
    private final KnowledgeHybridSearchService service = new KnowledgeHybridSearchService(store, scope,
            embedding, executor, new ProductSearchExecutionProperties(Duration.ofSeconds(2), 2, 2));

    @AfterEach
    void close() throws Exception {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void independentCapturedTopKValuesReachBothActualParallelSearchRoutes() {
        when(scope.findVerifiedActiveVersionIds(null,null,10_000)).thenReturn(List.of("20"));
        when(embedding.embed(List.of("Synthetic"))).thenReturn(List.of(new EmbeddingVector(0,List.of(1.0,0.0))));
        var limits=new java.util.concurrent.ConcurrentHashMap<KnowledgeSearchRetriever,Integer>();
        when(store.search(any(),any())).thenAnswer(inv->{KnowledgeSearchQuery q=inv.getArgument(1);limits.put(q.retriever(),q.limit());return new KnowledgeSearchPage(List.of(),0,false,q.retriever());});
        service.search(contract,new KnowledgeHybridSearchQuery("Synthetic",null,null),
                new com.example.smartmall.shared.model.KnowledgeRetrievalSettings(new java.math.BigDecimal("0.6"),2,7));
        assertThat(limits).containsEntry(KnowledgeSearchRetriever.BM25,2).containsEntry(KnowledgeSearchRetriever.KNN,7).hasSize(2);
    }

    @Test
    void runsBothRetrieversOnlyWithinVerifiedActiveScope() {
        when(scope.findVerifiedActiveVersionIds(null, "3", 10_000)).thenReturn(List.of("20", "21"));
        when(embedding.embed(List.of("耳机"))).thenReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1))));
        when(store.search(any(), any())).thenAnswer(invocation -> {
            KnowledgeSearchQuery query = invocation.getArgument(1);
            assertThat(query.activeVersionIds()).containsExactly("20", "21");
            assertThat(query.productId()).isEqualTo("3");
            return query.vectorQuery()
                    ? new KnowledgeSearchPage(List.of(hit("20", "20:2", 0.92,
                            KnowledgeSearchRetriever.KNN)), 1, false, KnowledgeSearchRetriever.KNN)
                    : new KnowledgeSearchPage(List.of(hit("20", "20:1", 3.1,
                            KnowledgeSearchRetriever.BM25)), 1, true, KnowledgeSearchRetriever.BM25);
        });

        var result = service.search(contract, new KnowledgeHybridSearchQuery("耳机", null, "3"));

        assertThat(result.keywordHits()).hasSize(1);
        assertThat(result.semanticHits()).hasSize(1);
        assertThat(result.candidateCount()).isEqualTo(2);
        assertThat(result.degradation()).isNull();
        assertThat(result.keywordMillis()).isGreaterThanOrEqualTo(0);
        assertThat(result.semanticMillis()).isGreaterThanOrEqualTo(0);
        assertThat(result.totalMillis()).isGreaterThanOrEqualTo(0);
    }

    @Test
    void emptyVerifiedScopeStopsBeforeEmbeddingOrElasticsearch() {
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of());

        var result = service.search(contract, new KnowledgeHybridSearchQuery("耳机", null, null));

        assertThat(result.keywordHits()).isEmpty();
        assertThat(result.semanticHits()).isEmpty();
        assertThat(result.degradation()).isNull();
        verifyNoInteractions(embedding, store);
    }

    @Test
    void quotaFailureKeepsVerifiedKeywordCandidatesAndExposesSafeDegradation() {
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        when(embedding.embed(List.of("售后"))).thenThrow(new EmbeddingQuotaExhaustedException());
        when(store.search(any(), any())).thenReturn(new KnowledgeSearchPage(
                List.of(hit("20", "20:1", 4.2, KnowledgeSearchRetriever.BM25)), 1, true,
                KnowledgeSearchRetriever.BM25));

        var result = service.search(contract, new KnowledgeHybridSearchQuery("售后", null, null));

        assertThat(result.keywordHits()).hasSize(1);
        assertThat(result.semanticHits()).isEmpty();
        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_QUOTA_EXHAUSTED);
        verify(store).search(any(), any());
    }

    @Test
    void invalidProviderVectorDegradesSemanticRouteWithoutCallingKnn() {
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        when(embedding.embed(List.of("售后"))).thenReturn(List.of(new EmbeddingVector(0, List.of(0.0, 0.0))));
        when(store.search(any(), any())).thenReturn(new KnowledgeSearchPage(List.of(), 0, true,
                KnowledgeSearchRetriever.BM25));

        var result = service.search(contract, new KnowledgeHybridSearchQuery("售后", null, null));

        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        assertThat(result.semanticHits()).isEmpty();
        org.mockito.Mockito.verify(store).search(any(), any());
    }

    @Test
    void physicalVectorSearchFailureIsUnavailableRatherThanAFalseEmbeddingFallback() {
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1))));
        when(store.search(any(), any())).thenAnswer(invocation -> {
            KnowledgeSearchQuery query = invocation.getArgument(1);
            if (query.vectorQuery()) {
                throw new KnowledgeSearchUnavailableException();
            }
            return new KnowledgeSearchPage(List.of(), 0, true, KnowledgeSearchRetriever.BM25);
        });

        assertThatThrownBy(() -> service.search(contract,
                new KnowledgeHybridSearchQuery("售后", null, null)))
                .isInstanceOf(KnowledgeSearchUnavailableException.class)
                .hasMessage("Knowledge search is temporarily unavailable.");
    }

    private static KnowledgeSearchHit hit(String versionId, String chunkId, double score,
            KnowledgeSearchRetriever retriever) {
        return new KnowledgeSearchHit("10", versionId, chunkId, "3", 1, 1,
                com.example.smartmall.search.domain.KnowledgeIndexDocument.sha256("知识内容"),
                "知识内容", score, retriever);
    }
}
