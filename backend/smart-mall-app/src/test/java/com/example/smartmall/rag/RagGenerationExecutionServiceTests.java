package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

import com.example.smartmall.rag.application.RagGenerationExecutionService;
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.application.RagStreamExecutionService;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RagGenerationExecutionServiceTests {

    private final ExecutorService executor = Executors.newFixedThreadPool(1);
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final RagStreamExecutionService streams = new RagStreamExecutionService(executor, scheduler,
            new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
    private final RagConcurrencyAdmission admission = mock(RagConcurrencyAdmission.class);
    private final RagConcurrencyAdmission.Permit permit = mock(RagConcurrencyAdmission.Permit.class);
    private final RagGenerationExecutionService service = new RagGenerationExecutionService(admission, streams);
    private final ConversationOwner owner = new ConversationOwner(42L, null);

    @AfterEach
    void close() {
        executor.shutdownNow();
        scheduler.shutdownNow();
    }

    @Test
    void releasesPermitWhenWorkerCompletes() throws Exception {
        when(admission.acquire(owner)).thenReturn(permit);
        CountDownLatch finished = new CountDownLatch(1);

        var handle = service.start(owner, (token, sink) -> finished.countDown(), event -> { });

        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(handle.await(Duration.ofSeconds(1))).isTrue();
        verify(permit).close();
    }

    @Test
    void releasesPermitWhenWorkerFails() throws Exception {
        when(admission.acquire(owner)).thenReturn(permit);
        CountDownLatch finished = new CountDownLatch(1);

        var handle = service.start(owner, (token, sink) -> {
            finished.countDown();
            throw new IllegalStateException("provider failure");
        }, event -> { });

        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(handle.await(Duration.ofSeconds(1))).isTrue();
        verify(permit).close();
    }

    @Test
    void releasesPermitWhenQueueRejects() {
        when(admission.acquire(owner)).thenReturn(permit);
        RagStreamExecutionService rejectingStreams = mock(RagStreamExecutionService.class);
        when(rejectingStreams.start(any(), any())).thenThrow(new RejectedExecutionException("queue full"));
        RagGenerationExecutionService rejectingService = new RagGenerationExecutionService(
                admission, rejectingStreams);

        assertThrows(RejectedExecutionException.class,
                () -> rejectingService.start(owner, (token, sink) -> { }, event -> { }));
        verify(permit).close();
    }

    @Test
    void cancellationWhileQueuedReleasesPermitWithoutRunningProvider() throws Exception {
        var occupied = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        executor.submit(() -> { occupied.countDown(); release.await(); return null; });
        assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
        when(admission.acquire(owner)).thenReturn(permit);
        var ran = new java.util.concurrent.atomic.AtomicBoolean();
        try {
            var handle = service.start(owner, (token, sink) -> ran.set(true), event -> { });
            handle.cancel();
            handle.cancel();
            verify(permit).close();
            release.countDown();
            executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
            assertThat(ran.get()).isFalse();
            verify(permit).close();
        } finally { release.countDown(); }
    }
}
