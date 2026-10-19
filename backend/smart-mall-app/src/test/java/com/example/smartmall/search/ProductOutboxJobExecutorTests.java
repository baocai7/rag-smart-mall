package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;

class ProductOutboxJobExecutorTests {
    ProductOutboxLeaseService leases = mock(ProductOutboxLeaseService.class);
    ProductOutboxWorkerService worker = mock(ProductOutboxWorkerService.class);
    ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
    ScheduledFuture<?> timer = mock(ScheduledFuture.class);
    AtomicReference<Runnable> tick = new AtomicReference<>();
    AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-19T00:00:00Z"));
    Clock clock = new Clock() {
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now.get(); }
    };
    ProductOutboxClaim claim = ProductOutboxJobSchedulerTests.claim(1);
    ProductOutboxJobExecutor executor;

    @BeforeEach
    void setup() {
        doAnswer(invocation -> { tick.set(invocation.getArgument(0)); return timer; })
                .when(scheduler).scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());
        executor = new ProductOutboxJobExecutor(leases, worker, scheduler,
                new ProductOutboxWorkerProperties(true, 1, 5000, 0, 20000, Duration.ofSeconds(5)), clock);
    }

    @Test
    void independentlyRenewsLeaseDuringWorkAndCancelsHeartbeatAfterCompletion() {
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            tick.get().run();
            ((Runnable) invocation.getArgument(2)).run();
            return new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null);
        });
        executor.execute(claim, "owner");
        verify(leases, times(3)).heartbeat(claim, "owner");
        verify(leases, never()).fail(any(), any(), any());
        verify(timer).cancel(false);
    }

    @Test
    void lostLeaseInterruptsWorkAndNeverRecordsOldOwnerFailure() {
        var count = new AtomicInteger();
        doAnswer(invocation -> {
            if (count.incrementAndGet() > 1) throw new IllegalStateException("private db error");
            return null;
        }).when(leases).heartbeat(claim, "owner");
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            tick.get().run();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            ((Runnable) invocation.getArgument(2)).run();
            throw new AssertionError("Old owner must not continue.");
        });
        executor.execute(claim, "owner");
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
        verify(leases, never()).fail(any(), any(), any());
    }

    @Test
    void runtimeDeadlineRecordsOnlyTypedTimeoutAfterStoppingHeartbeat() {
        when(worker.process(eq(claim), eq("owner"), any())).thenAnswer(invocation -> {
            now.set(now.get().plusSeconds(6));
            tick.get().run();
            ((Runnable) invocation.getArgument(2)).run();
            throw new AssertionError("Timed out work must stop.");
        });
        executor.execute(claim, "owner");
        verify(leases).fail(claim, "owner", ProductIndexFailure.WORKER_TIMEOUT);
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
    }

    @Test
    void recordedProviderFailureIsNotWrittenTwice() {
        when(worker.process(eq(claim), eq("owner"), any())).thenReturn(new ProductOutboxWorkerService.Result(
                ProductOutboxWorkerService.Status.FAILURE_RECORDED, ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
        executor.execute(claim, "owner");
        verify(leases, never()).fail(any(), any(), any());
    }
}
