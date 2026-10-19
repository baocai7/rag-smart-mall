package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
import com.example.smartmall.rag.application.RagStreamRecoveryService;
import com.example.smartmall.rag.domain.RagConversationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RagStreamRecoveryServiceTests {

    @Test
    void recoveryCutoffIsAfterExecutionDeadlineAndUsesBoundedBatch() throws Exception {
        RagConversationRepository conversations = mock(RagConversationRepository.class);
        when(conversations.failStaleAssistantMessages(any(), eq(25), any(), any(), any())).thenReturn(3);
        Clock clock = Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC);
        var service = new RagStreamRecoveryService(conversations,
                new RagStreamExecutionProperties(Duration.ofSeconds(20), 1, 1),
                new RagStreamRecoveryProperties(true, 25, 1_000, 0, Duration.ofSeconds(10)), clock);

        assertThat(service.recoverBatch()).isEqualTo(3);

        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<byte[]> hash = ArgumentCaptor.forClass(byte[].class);
        verify(conversations).failStaleAssistantMessages(cutoff.capture(), eq(25),
                eq("Assistant stream ended before completion."), hash.capture(),
                eq("{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}"));
        assertThat(cutoff.getValue()).isEqualTo(LocalDateTime.of(2026, 10, 19, 11, 59, 30));
        assertThat(hash.getValue()).isEqualTo(MessageDigest.getInstance("SHA-256")
                .digest("Assistant stream ended before completion.".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void recoverySettingsRejectUnsafePollingAndGraceBounds() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                new RagStreamRecoveryProperties(true, 0, 999, 0, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
