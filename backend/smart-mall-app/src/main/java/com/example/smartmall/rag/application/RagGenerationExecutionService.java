package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.ConversationOwner;
import java.util.Objects;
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
        try {
            return streams.start((token, guardedSink) -> {
                try {
                    work.run(token, guardedSink);
                } finally {
                    permit.close();
                }
            }, sink);
        } catch (RuntimeException exception) {
            permit.close();
            throw exception;
        }
    }
}
