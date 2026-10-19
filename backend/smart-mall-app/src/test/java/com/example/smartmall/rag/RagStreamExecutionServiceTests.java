package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.application.RagStreamExecutionService;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RagStreamExecutionServiceTests {

    private final ExecutorService executor = Executors.newFixedThreadPool(1);
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final RagStreamExecutionService service = new RagStreamExecutionService(executor, scheduler,
            new RagStreamExecutionProperties(Duration.ofMillis(100), 1, 1));

    @AfterEach
    void close() {
        executor.shutdownNow();
        scheduler.shutdownNow();
    }

    @Test
    void clientCancellationInterruptsProviderWork() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch stopped = new CountDownLatch(1);
        var handle = service.start((token, sink) -> {
            started.countDown();
            try {
                while (true) {
                    token.throwIfCancelled();
                    Thread.sleep(1_000);
                }
            } catch (InterruptedException exception) {
                stopped.countDown();
                throw exception;
            }
        }, event -> { });

        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(handle.cancel()).isTrue();
        assertThat(stopped.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(handle.isCancelled()).isTrue();
    }

    @Test
    void deadlineCancelsAStalledProviderWork() throws Exception {
        CountDownLatch stopped = new CountDownLatch(1);
        var handle = service.start((token, sink) -> {
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException exception) {
                stopped.countDown();
                throw exception;
            }
        }, event -> { });

        assertThat(stopped.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(handle.isCancelled()).isTrue();
    }

    @Test
    void cancellationListenersRunOnceEvenWhenRegisteredAfterCancel() {
        var first = new java.util.concurrent.atomic.AtomicInteger();
        var late = new java.util.concurrent.atomic.AtomicInteger();
        var handle = service.start((token, sink) -> Thread.sleep(1_000), event -> { });
        handle.onCancellation(first::incrementAndGet);
        handle.onCancellation(() -> { throw new IllegalStateException("synthetic cleanup failure"); });
        handle.cancel();
        handle.onCancellation(late::incrementAndGet);
        handle.cancel();
        assertThat(first.get()).isEqualTo(1);
        assertThat(late.get()).isEqualTo(1);
    }

    @Test
    void rejectedDeadlineSchedulerCancelsQueuedWork() throws Exception {
        var occupied = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        executor.submit(() -> { occupied.countDown(); release.await(); return null; });
        assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
        var ran = new java.util.concurrent.atomic.AtomicBoolean();
        scheduler.shutdown();
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.start(
                    (token, sink) -> ran.set(true), event -> { }))
                    .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
            release.countDown();
            executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
            assertThat(ran.get()).isFalse();
        } finally { release.countDown(); }
    }

    @Test
    void cancellationRaisedInsideWorkRunsAllCleanupListenersWithoutInterrupt() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var cleaned = new CountDownLatch(1);
        var cleanupInterrupted = new java.util.concurrent.atomic.AtomicBoolean(true);
        var secondCleanup = new java.util.concurrent.atomic.AtomicInteger();
        var handle = service.start((token, sink) -> {
            started.countDown();
            release.await();
            Thread.currentThread().interrupt();
            throw new java.util.concurrent.CancellationException("Synthetic owner revocation");
        }, event -> { });
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        handle.onCancellation(() -> {
            cleanupInterrupted.set(Thread.currentThread().isInterrupted());
            cleaned.countDown();
        });
        handle.onCancellation(() -> {
            assertThat(Thread.currentThread().isInterrupted()).isFalse();
            secondCleanup.incrementAndGet();
        });
        release.countDown();
        assertThat(cleaned.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(cleanupInterrupted.get()).isFalse();
        assertThat(handle.isCancelled()).isTrue();
        executor.submit(() -> { }).get(1, TimeUnit.SECONDS);
        assertThat(secondCleanup.get()).isEqualTo(1);
    }
}
