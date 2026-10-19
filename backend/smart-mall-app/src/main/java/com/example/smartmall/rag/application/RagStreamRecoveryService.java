package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagConversationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Converts work abandoned by a crashed or disconnected application instance into a retryable fact. */
@Service
public class RagStreamRecoveryService {

    static final String FAILURE_CONTENT = "Assistant stream ended before completion.";
    static final String FAILURE_METADATA = "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}";

    private final RagConversationRepository conversations;
    private final RagStreamExecutionProperties streamProperties;
    private final RagStreamRecoveryProperties recoveryProperties;
    private final Clock clock;

    public RagStreamRecoveryService(RagConversationRepository conversations,
            RagStreamExecutionProperties streamProperties, RagStreamRecoveryProperties recoveryProperties,
            Clock clock) {
        this.conversations = conversations;
        this.streamProperties = streamProperties;
        this.recoveryProperties = recoveryProperties;
        this.clock = clock;
    }

    @Transactional
    public int recoverBatch() {
        LocalDateTime cutoff = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .minus(streamProperties.timeout()).minus(recoveryProperties.gracePeriod());
        return conversations.failStaleAssistantMessages(cutoff, recoveryProperties.batchSize(),
                FAILURE_CONTENT, sha256(FAILURE_CONTENT), FAILURE_METADATA);
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
