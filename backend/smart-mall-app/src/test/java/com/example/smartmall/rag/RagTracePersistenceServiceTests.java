package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentCaptor.forClass;

import com.example.smartmall.rag.application.RagTracePersistenceService;
import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.RagObservabilityRepository;
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
import com.example.smartmall.rag.domain.RagTraceRecord;
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import com.example.smartmall.rag.domain.TraceSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RagTracePersistenceServiceTests {

    private RagObservabilityRepository repository;
    private RagTracePersistenceService service;

    @BeforeEach
    void setUp() {
        repository = mock(RagObservabilityRepository.class);
        service = new RagTracePersistenceService(repository, new ObjectMapper(),
                Clock.fixed(Instant.parse("2026-10-17T03:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void hashesRawQueryAndOnlySendsRedactedTraceToRepository() throws Exception {
        TraceSnapshot trace = trace("这款耳机支持多设备切换吗？", "KNOWLEDGE", "COMPLETED");
        CitationSnapshot citation = citation("支持多设备快速切换。");

        RagTracePersistenceResult result = service.persist(trace,
                List.of(candidate(true, "支持多设备快速切换。")), List.of(citation));

        assertThat(result.traceId()).isEqualTo(trace.traceId());
        var traceCaptor = forClass(RagTraceRecord.class);
        verify(repository).insertTrace(anyLong(), traceCaptor.capture());
        assertThat(traceCaptor.getValue().queryHash()).isEqualTo(MessageDigest.getInstance("SHA-256")
                .digest("这款耳机支持多设备切换吗？".getBytes(StandardCharsets.UTF_8)));
        verify(repository).insertRetrievalHits(anyLong(), any());
        verify(repository).insertCitations(88052003L, List.of(citation));
    }

    @Test
    void rejectsSensitiveMetadataAndCitationsOutsideSelectedCandidates() {
        TraceSnapshot trace = trace("query", "KNOWLEDGE", "COMPLETED");
        RetrievalHitSnapshot sensitive = new RetrievalHitSnapshot("KNN", 1, 88043001L, 88041001L,
                88042002L, 88010001L, 0.9, true, 1, null,
                "{\"api_key\":\"should-not-be-stored\"}");
        assertThatThrownBy(() -> service.persist(trace,
                List.of(new RagRetrievalCandidate(sensitive, "safe", "智听 Pro 商品知识", 2)), List.of()))
                .isInstanceOf(IllegalArgumentException.class);

        CitationSnapshot notSelected = citation("not in candidates");
        assertThatThrownBy(() -> service.persist(trace,
                List.of(candidate(false, "not in candidates")), List.of(notSelected)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidRouteStatusRankScoreAndNonContiguousCitationOrdinals() {
        assertThatThrownBy(() -> service.persist(trace("q", "RAG", "COMPLETED"), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "RUNNING"), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        RetrievalHitSnapshot invalidScore = new RetrievalHitSnapshot("BM25", 1, 88043001L, 88041001L,
                88042002L, 88010001L, Double.NaN, true, 1, hash("q"), null);
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "COMPLETED"),
                List.of(new RagRetrievalCandidate(invalidScore, "q", "智听 Pro 商品知识", 2)), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        CitationSnapshot ordinalTwo = new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 2,
                1, "知识", 2, "q");
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "COMPLETED"),
                List.of(candidate(true, "q")), List.of(ordinalTwo)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void extractiveGuideEvidenceIsCitableWithoutPretendingItWasInjectedIntoAModelPrompt() {
        var c=candidate(false,"Synthetic excerpt");var h=c.hit();
        var extractive=new RagRetrievalCandidate(new RetrievalHitSnapshot(h.retrieverType(),h.rankNo(),h.chunkId(),h.sourceId(),h.knowledgeVersionId(),h.productId(),h.score(),false,h.pageNo(),h.contentHash(),"{\"usage\":\"EXTRACTIVE_GUIDE\"}"),c.content(),c.sourceTitle(),c.sourceVersion());
        assertThat(service.persist(trace("q","SEARCH","COMPLETED"),List.of(extractive),List.of(citation("Synthetic excerpt"))).citationCount()).isEqualTo(1);
        assertThatThrownBy(()->service.persist(trace("q","KNOWLEDGE","COMPLETED"),List.of(extractive),List.of(citation("Synthetic excerpt")))).isInstanceOf(IllegalArgumentException.class);
    }

    private TraceSnapshot trace(String query, String route, String status) {
        return new TraceSnapshot("01KDM0TRACE000000000000002", query, 88051001L, 88000001L, 88052001L,
                88052003L, route, status, null, null, null, "knowledge-v2", 5, 1, 0,
                42, 0, 180, 260, 482, 44, 28, null,
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                Instant.parse("2026-10-17T03:00:00.500Z").atOffset(ZoneOffset.UTC).toLocalDateTime());
    }

    private RagRetrievalCandidate candidate(boolean selected, String content) {
        RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", 1, 88043001L, 88041001L, 88042002L,
                88010001L, 0.91, selected, 1, hash(content), "{\"channel\":\"hybrid\"}");
        return new RagRetrievalCandidate(hit, content, "智听 Pro 商品知识", 2);
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private CitationSnapshot citation(String quote) {
        return new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1,
                1, "智听 Pro 商品知识", 2, quote);
    }
}
