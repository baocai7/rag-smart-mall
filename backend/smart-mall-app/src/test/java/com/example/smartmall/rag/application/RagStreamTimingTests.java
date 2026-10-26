package com.example.smartmall.rag.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RagStreamTimingTests {
    @Test
    void separatesFirstTokenGenerationAndCompletionAndKeepsFirstToken() {
        AtomicLong now = new AtomicLong();
        RagStreamTiming timing = new RagStreamTiming(now::get);
        now.set(TimeUnit.MILLISECONDS.toNanos(10));
        timing.startGeneration();
        now.set(TimeUnit.MILLISECONDS.toNanos(60));
        timing.recordFirstToken();
        now.set(TimeUnit.MILLISECONDS.toNanos(150));
        timing.recordFirstToken();
        timing.finishGeneration();
        assertThat(timing.firstTokenMs()).isEqualTo(60);
        assertThat(timing.generationMs()).isEqualTo(140);
        now.set(TimeUnit.MILLISECONDS.toNanos(170));
        assertThat(timing.totalMs()).isEqualTo(170);
        assertThat(timing.generationMs()).isEqualTo(140);
    }

    @Test
    void zeroMillisecondFirstTokenIsNotOverwrittenAndLargeDurationsAreBounded() {
        AtomicLong now = new AtomicLong();
        RagStreamTiming timing = new RagStreamTiming(now::get);
        timing.startGeneration();
        timing.recordFirstToken();
        now.set(TimeUnit.MILLISECONDS.toNanos((long) Integer.MAX_VALUE + 100));
        timing.recordFirstToken();
        timing.finishGeneration();
        assertThat(timing.firstTokenMs()).isZero();
        assertThat(timing.generationMs()).isEqualTo(Integer.MAX_VALUE);
        assertThat(timing.totalMs()).isEqualTo(Integer.MAX_VALUE);
    }
}
