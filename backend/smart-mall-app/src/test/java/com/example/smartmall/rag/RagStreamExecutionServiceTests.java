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
}
