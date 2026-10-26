package com.example.smartmall.rag.application;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/** Monotonic worker timings; transport admission and queue time are measured by the HTTP client. */
final class RagStreamTiming {
    private final LongSupplier nanoTime;
    private final long started;
    private final AtomicInteger firstToken = new AtomicInteger(-1);
    private long generationStarted;
    private int generation;

    RagStreamTiming() {
        this(System::nanoTime);
    }

    RagStreamTiming(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.started = nanoTime.getAsLong();
    }

    void startGeneration() {
        generationStarted = nanoTime.getAsLong();
    }

    void recordFirstToken() {
        firstToken.compareAndSet(-1, totalMs());
    }

    void finishGeneration() {
        generation = millis(nanoTime.getAsLong() - generationStarted);
    }

    int firstTokenMs() {
        return Math.max(0, firstToken.get());
    }

    int generationMs() {
        return generation;
    }

    int totalMs() {
        return millis(nanoTime.getAsLong() - started);
    }

    private static int millis(long nanos) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, TimeUnit.NANOSECONDS.toMillis(nanos)));
    }
}
