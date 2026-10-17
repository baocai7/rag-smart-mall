package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagSseEvent;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/** Bounded provider-neutral stream execution with deadline and cooperative cancellation. */
@Service
public class RagStreamExecutionService {

    private final ExecutorService executor;
    private final ScheduledExecutorService scheduler;
    private final Duration timeout;

    public RagStreamExecutionService(@Qualifier("ragStreamExecutor") ExecutorService executor,
            @Qualifier("ragStreamScheduler") ScheduledExecutorService scheduler,
            RagStreamExecutionProperties properties) {
        this.executor = executor;
        this.scheduler = scheduler;
        this.timeout = properties.timeout();
    }

    public StreamHandle start(StreamWork work, Consumer<RagSseEvent> sink) {
        Objects.requireNonNull(work, "work");
        Objects.requireNonNull(sink, "sink");
        CancellationToken token = new CancellationToken();
        AtomicReference<Future<?>> futureRef = new AtomicReference<>();
        AtomicReference<ScheduledFuture<?>> timeoutRef = new AtomicReference<>();
        StreamHandle handle = new StreamHandle(token, futureRef, timeoutRef);
        Future<?> future = executor.submit(() -> {
            try {
                work.run(token, event -> {
                    token.throwIfCancelled();
                    sink.accept(event);
                });
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                token.cancel();
            } catch (CancellationException exception) {
                token.cancel();
            } catch (Exception exception) {
                token.fail(exception);
            } finally {
                ScheduledFuture<?> timeoutTask = timeoutRef.get();
                if (timeoutTask != null) {
                    timeoutTask.cancel(false);
                }
            }
        });
        futureRef.set(future);
        timeoutRef.set(scheduler.schedule(handle::cancel, timeout.toMillis(), TimeUnit.MILLISECONDS));
        return handle;
    }

    @FunctionalInterface
    public interface StreamWork {
        void run(CancellationToken token, Consumer<RagSseEvent> sink) throws Exception;
    }

    public static final class CancellationToken {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();

        public boolean isCancelled() {
            return cancelled.get();
        }

        public void throwIfCancelled() {
            if (isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("RAG stream was cancelled.");
            }
        }

        private void cancel() {
            cancelled.set(true);
        }

        private void fail(Throwable throwable) {
            failure.compareAndSet(null, throwable);
        }
    }

    public static final class StreamHandle {
        private final CancellationToken token;
        private final AtomicReference<Future<?>> future;
        private final AtomicReference<ScheduledFuture<?>> timeout;

        private StreamHandle(CancellationToken token, AtomicReference<Future<?>> future,
                AtomicReference<ScheduledFuture<?>> timeout) {
            this.token = token;
            this.future = future;
            this.timeout = timeout;
        }

        public boolean cancel() {
            token.cancel();
            ScheduledFuture<?> timeoutTask = timeout.get();
            if (timeoutTask != null) {
                timeoutTask.cancel(false);
            }
            Future<?> task = future.get();
            return task == null || task.cancel(true);
        }

        public boolean isCancelled() {
            return token.isCancelled();
        }

        public boolean await(Duration duration) throws InterruptedException {
            Future<?> task = future.get();
            if (task == null) {
                return false;
            }
            try {
                task.get(duration.toNanos(), TimeUnit.NANOSECONDS);
                return true;
            } catch (java.util.concurrent.TimeoutException exception) {
                return false;
            } catch (java.util.concurrent.ExecutionException | CancellationException exception) {
                return true;
            }
        }
    }
}
