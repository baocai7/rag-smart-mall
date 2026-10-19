package com.example.smartmall.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
import com.example.smartmall.knowledge.application.KnowledgeEmbeddingWorkerService;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KnowledgeEmbeddingWorkerServiceTests {

    @Mock KnowledgeVersionDocumentService documentService;
    @Mock KnowledgeChunkingService chunkingService;
    @Mock EmbeddingClient embeddingClient;
    @Mock KnowledgeVersionIndexContextRepository contextRepository;
    @Mock KnowledgeIndexWritePort indexWriter;
    @Mock KnowledgeIndexJobCompletionService completion;
    @Mock KnowledgeIndexJobStageService stageService;

    private KnowledgeEmbeddingWorkerService service;
    private KnowledgeIndexJobClaim claim;
    private List<KnowledgeChunk> chunks;

    @BeforeEach
    void setUp() {
        service = new KnowledgeEmbeddingWorkerService(documentService, chunkingService, embeddingClient,
                contextRepository, indexWriter, completion, stageService);
        claim = new KnowledgeIndexJobClaim(11L, "JOB-11", 22L, KnowledgeIndexStage.SPLIT, 0,
                LocalDateTime.now().plusMinutes(1));
        chunks = List.of(
                new KnowledgeChunk(1, 2, "售后支持七天。", KnowledgeChunkingServiceTestData.hash("售后支持七天。")),
                new KnowledgeChunk(2, 3, "商品支持退货。", KnowledgeChunkingServiceTestData.hash("商品支持退货。")));
        lenient().when(embeddingClient.maxBatchSize()).thenReturn(10);
        when(contextRepository.findByVersionId(22L)).thenReturn(
                Optional.of(new KnowledgeVersionIndexContext(22L, 33L, 44L)));
        when(documentService.parseVersion(22L)).thenReturn(
                new ParsedKnowledgeDocument("demo", List.of(), 20));
        when(chunkingService.chunk(any())).thenReturn(chunks);
        lenient().when(embeddingClient.embed(List.of("售后支持七天。", "商品支持退货。")))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2)),
                        new EmbeddingVector(1, List.of(0.3, 0.4))));
        lenient().when(indexWriter.writeAndVerifyKnowledge(any())).thenReturn(
                new KnowledgeIndexWriteResult("smart-mall-dev_knowledge_chunk_v1", "22", 2));
    }

    @Test
    void verifiesEsBeforeRegisteringMysqlChunks() {
        KnowledgeEmbeddingWorkerService.WorkerResult result = service.process(claim, "worker-a");

        assertEquals(KnowledgeIndexStage.VERIFY, result.stage());
        assertEquals(2, result.chunkCount());
        InOrder order = inOrder(indexWriter, completion);
        order.verify(indexWriter).writeAndVerifyKnowledge(any());
        order.verify(completion).registerVerified(eq(claim), eq("worker-a"), eq(33L), any());
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.SPLIT,
                KnowledgeIndexStage.EMBED, 45);
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.EMBED,
                KnowledgeIndexStage.WRITE_ES, 65);
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.WRITE_ES,
                KnowledgeIndexStage.VERIFY, 90);
    }

    @Test
    void rejectsEmbeddingCountMismatchBeforeEsWrite() {
        when(embeddingClient.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));

        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        verify(indexWriter, never()).writeAndVerifyKnowledge(any());
        org.mockito.Mockito.verifyNoInteractions(completion);
    }

    @Test
    void retriesAtWriteStageWithoutRepeatingStageTransitions() {
        KnowledgeIndexJobClaim writeClaim = new KnowledgeIndexJobClaim(11L, "JOB-11", 22L,
                KnowledgeIndexStage.WRITE_ES, 0, LocalDateTime.now().plusMinutes(1));

        KnowledgeEmbeddingWorkerService.WorkerResult result = service.process(writeClaim, "worker-a");

        assertEquals(KnowledgeIndexStage.VERIFY, result.stage());
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.WRITE_ES,
                KnowledgeIndexStage.VERIFY, 90);
        verify(stageService, never()).advance(eq(11L), eq("worker-a"),
                eq(KnowledgeIndexStage.SPLIT), any(), any(Integer.class));
    }

    @Test
    void splitsLargeDocumentAndRestoresGlobalIndicesFromReorderedBatches() {
        var large = java.util.stream.IntStream.rangeClosed(1, 65)
                .mapToObj(i -> new KnowledgeChunk(i, i, "chunk-" + i,
                        KnowledgeChunkingServiceTestData.hash("chunk-" + i))).toList();
        when(chunkingService.chunk(any())).thenReturn(large);
        when(embeddingClient.embed(any())).thenAnswer(call -> {
            List<String> texts = call.getArgument(0);
            org.junit.jupiter.api.Assertions.assertTrue(texts.size() <= 10);
            return java.util.stream.IntStream.range(0, texts.size()).mapToObj(i ->
                    new EmbeddingVector(texts.size() - i - 1,
                            List.of(Double.valueOf(texts.get(texts.size() - i - 1).substring(6)), 0.5)))
                    .toList();
        });
        when(indexWriter.writeAndVerifyKnowledge(any())).thenAnswer(call -> {
            List<com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest> documents = call.getArgument(0);
            assertEquals(65, documents.size());
            for (var document : documents) {
                assertEquals((double) document.chunkNo(), document.embedding().getFirst());
            }
            return new KnowledgeIndexWriteResult("smart-mall-dev_knowledge_chunk_v1", "22", 65);
        });

        assertEquals(65, service.process(claim, "worker-a").chunkCount());
        verify(embeddingClient, org.mockito.Mockito.times(7)).embed(any());
    }

    @Test
    void failedLaterBatchNeverWritesPartialEsOrMysqlData() {
        when(embeddingClient.maxBatchSize()).thenReturn(1);
        when(embeddingClient.embed(List.of("售后支持七天。")))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));
        when(embeddingClient.embed(List.of("商品支持退货。")))
                .thenThrow(new IllegalStateException("provider unavailable"));

        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    @Test
    void lostLeaseStopsBeforeTheNextBatchAndBeforeIndexWrite() {
        when(embeddingClient.maxBatchSize()).thenReturn(1);
        when(embeddingClient.embed(List.of("售后支持七天。")))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a", () -> {
            if (checks.incrementAndGet() == 3) throw new IllegalStateException("lease lost");
        }));
        verify(embeddingClient, org.mockito.Mockito.times(1)).embed(any());
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    @Test
    void duplicateBatchIndicesNeverReachIndexWriter() {
        when(embeddingClient.embed(any())).thenReturn(List.of(
                new EmbeddingVector(0, List.of(0.1, 0.2)),
                new EmbeddingVector(0, List.of(0.3, 0.4))));
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    private static final class KnowledgeIndexJobStageServiceTestData {
    }

    private static final class KnowledgeChunkingServiceTestData {
        static String hash(String text) {
            try {
                return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            } catch (java.security.NoSuchAlgorithmException exception) {
                throw new AssertionError(exception);
            }
        }
    }
}
