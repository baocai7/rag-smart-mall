package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.ConversationOwner;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/**
 * Connects Redis admission to the bounded generation worker.
 *
 * <p>The permit is acquired before queueing and released in the worker's finally block. Queue
 * rejection also releases it synchronously, so capacity cannot be leaked by an executor failure.</p>
 */
@Service
public class RagGenerationExecutionService {

    private final RagConcurrencyAdmission admission;
    private final RagStreamExecutionService streams;

    public RagGenerationExecutionService(RagConcurrencyAdmission admission,
            RagStreamExecutionService streams) {
        this.admission = Objects.requireNonNull(admission, "admission");
        this.streams = Objects.requireNonNull(streams, "streams");
    }

    public RagStreamExecutionService.StreamHandle start(ConversationOwner owner,
            RagStreamExecutionService.StreamWork work, Consumer<RagSseEvent> sink) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(work, "work");
        Objects.requireNonNull(sink, "sink");
        RagConcurrencyAdmission.Permit permit = admission.acquire(owner);
        AtomicBoolean claimed = new AtomicBoolean();
        AtomicBoolean released = new AtomicBoolean();
        Runnable release = () -> { if (released.compareAndSet(false, true)) permit.close(); };
        try {
            var handle = streams.start((token, guardedSink) -> {
                if (!claimed.compareAndSet(false, true)) return;
                try {
                    token.throwIfCancelled();
                    work.run(token, guardedSink);
                } finally {
                    release.run();
                }
            }, sink);
            handle.onCancellation(() -> {
                if (claimed.compareAndSet(false, true)) release.run();
            });
            return handle;
        } catch (RuntimeException exception) {
            release.run();
            throw exception;
        }
    }
}
