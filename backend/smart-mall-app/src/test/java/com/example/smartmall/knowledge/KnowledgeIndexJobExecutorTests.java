package com.example.smartmall.knowledge;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobExecutorTests {
    private final KnowledgeIndexJobWorkerService leases = mock(KnowledgeIndexJobWorkerService.class);
    private final KnowledgeParseWorkerService parser = mock(KnowledgeParseWorkerService.class);
    private final KnowledgeEmbeddingWorkerService embeddings = mock(KnowledgeEmbeddingWorkerService.class);
    private final KnowledgeIndexJobStageService stages = mock(KnowledgeIndexJobStageService.class);
    private final KnowledgeIndexJobCompletionService completion = mock(KnowledgeIndexJobCompletionService.class);
    private final KnowledgeIndexReadAliasPort alias = mock(KnowledgeIndexReadAliasPort.class);
    private final ScheduledExecutorService timer = mock(ScheduledExecutorService.class);
    private final ScheduledFuture<?> future = mock(ScheduledFuture.class);
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-19T05:00:00Z"));
    private final Clock clock = mock(Clock.class);
    private final KnowledgeIndexJobClaim claim = claim(KnowledgeIndexStage.SPLIT);
    private final AtomicReference<Runnable> tick = new AtomicReference<>();
    private KnowledgeIndexJobExecutor executor;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenAnswer(call -> now.get());
        doAnswer(call -> { tick.set(call.getArgument(0)); return future; })
                .when(timer).scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());
        executor = new KnowledgeIndexJobExecutor(leases, parser, embeddings, stages, completion,
                alias, timer, new KnowledgeIndexWorkerProperties(), clock);
    }

    @AfterEach
    void clearInterrupt() { Thread.interrupted(); }

    @Test
    void connectsParseEmbeddingAliasAndCompletionInOrder() {
        when(parser.process(any(), eq("worker"))).thenReturn(
                new KnowledgeParseWorkerService.ParseWorkerResult("INDEXING", 2, 100));
        when(embeddings.process(any(), eq("worker"), any())).thenAnswer(call -> {
            assertEquals(KnowledgeIndexStage.SPLIT, ((KnowledgeIndexJobClaim) call.getArgument(0)).stage());
            ((Runnable) call.getArgument(2)).run();
            return verified(KnowledgeIndexStage.VERIFY);
        });
        when(alias.ensureReadable("test_knowledge_chunk_v1")).thenReturn(1);
        var pending = claim(KnowledgeIndexStage.PENDING);
        executor.execute(pending, "worker");
        var order = inOrder(parser, embeddings, stages, alias, completion);
        order.verify(parser).process(pending, "worker");
        order.verify(embeddings).process(any(), eq("worker"), any());
        order.verify(stages).advance(1L, "worker", KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.SWITCH_ALIAS, 95);
        order.verify(alias).ensureReadable("test_knowledge_chunk_v1");
        order.verify(completion).succeed(pending, "worker", 1);
        verify(future).cancel(false);
    }

    @Test
    void stopsAfterParserRequiresReview() {
        when(parser.process(any(), anyString())).thenReturn(
                new KnowledgeParseWorkerService.ParseWorkerResult("NEEDS_REVIEW", 2, 0));
        executor.execute(claim(KnowledgeIndexStage.PENDING), "worker");
        verifyNoInteractions(embeddings, stages, alias, completion);
        verify(future).cancel(false);
    }

    @Test
    void quotaFailureIsRecordedOnceWithoutAliasOrAutomaticRetry() {
        when(embeddings.process(any(), anyString(), any())).thenThrow(new EmbeddingQuotaExhaustedException());
        executor.execute(claim, "worker");
        verify(completion).fail(claim, "worker", "MODEL_QUOTA_EXHAUSTED");
        verify(completion, never()).succeed(any(), anyString(), anyInt());
        verifyNoInteractions(alias);
        verify(embeddings, times(1)).process(any(), anyString(), any());
    }

    @Test
    void storageOutageDuringParseUsesBoundedRetryWithoutEmbeddingOrAlias() {
        var pending = claim(KnowledgeIndexStage.PENDING);
        when(parser.process(any(), anyString())).thenThrow(
                new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "private-provider-diagnostic"));
        executor.execute(pending, "worker");
        verify(completion).retryAfterDependencyFailure(pending, "worker", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
        verify(completion, never()).fail(any(), anyString(), anyString());
        verifyNoInteractions(embeddings, alias, stages);
    }

    @Test
    void transientEmbeddingFailureUsesBoundedRetryWithoutPublishing() {
        when(embeddings.process(any(), anyString(), any())).thenThrow(new EmbeddingUnavailableException());
        executor.execute(claim, "worker");
        verify(completion).retryAfterDependencyFailure(claim, "worker", "EMBEDDING_UNAVAILABLE");
        verify(completion, never()).fail(any(), anyString(), anyString());
        verifyNoInteractions(alias);
    }

    @Test
    void backgroundHeartbeatRenewsWhileEmbeddingRuns() {
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            tick.get().run();
            return verified(KnowledgeIndexStage.VERIFY);
        });
        when(alias.ensureReadable(anyString())).thenReturn(1);
        executor.execute(claim, "worker");
        verify(leases, atLeast(5)).heartbeat(1L, "worker");
        verify(completion).succeed(claim, "worker", 1);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    void lostLeaseInterruptsWorkAndNeverOverwritesNewOwnersState() {
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            doThrow(new IllegalStateException("lost lease")).when(leases).heartbeat(1L, "worker");
            tick.get().run();
            assertTrue(Thread.currentThread().isInterrupted());
            ((Runnable) call.getArgument(2)).run();
            return verified(KnowledgeIndexStage.VERIFY);
        });
        executor.execute(claim, "worker");
        verifyNoInteractions(alias, completion);
        assertFalse(Thread.currentThread().isInterrupted());
        // A cancelled timer task that was already queued must not interrupt subsequent work.
        tick.get().run();
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    void timeLimitInterruptsWorkAndRecordsSafeTerminalFailure() {
        when(embeddings.process(any(), anyString(), any())).thenAnswer(call -> {
            now.set(now.get().plus(Duration.ofMinutes(11)));
            tick.get().run();
            ((Runnable) call.getArgument(2)).run();
            return verified(KnowledgeIndexStage.VERIFY);
        });
        executor.execute(claim, "worker");
        verify(completion).fail(claim, "worker", "KNOWLEDGE_INDEX_TIMEOUT");
        verifyNoInteractions(alias);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    void resumesAliasStageWithoutRepeatingItsTransition() {
        var recovered = claim(KnowledgeIndexStage.SWITCH_ALIAS);
        when(embeddings.process(eq(recovered), anyString(), any())).thenReturn(verified(KnowledgeIndexStage.SWITCH_ALIAS));
        when(alias.ensureReadable(anyString())).thenReturn(1);
        executor.execute(recovered, "worker");
        verifyNoInteractions(parser, stages);
        verify(completion).succeed(recovered, "worker", 1);
    }

    private static KnowledgeIndexJobClaim claim(KnowledgeIndexStage stage) {
        return new KnowledgeIndexJobClaim(1, "job", 2, stage, 0, LocalDateTime.of(2026, 10, 19, 5, 1));
    }

    private static KnowledgeEmbeddingWorkerService.WorkerResult verified(KnowledgeIndexStage stage) {
        return new KnowledgeEmbeddingWorkerService.WorkerResult("test_knowledge_chunk_v1", 2, 2, stage);
    }
}
