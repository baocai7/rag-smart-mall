package com.example.smartmall.integration;

import java.time.*;
import java.util.concurrent.atomic.AtomicReference;

/** Shared mutable UTC clock for knowledge upload registration/cleanup HTTP ITs. */
final class KnowledgeUploadTestClock extends Clock {
    final AtomicReference<Instant> value=new AtomicReference<>(Instant.now());
    void advance(Duration duration){value.updateAndGet(i -> i.plus(duration));}
    @Override public ZoneId getZone(){return ZoneOffset.UTC;}
    @Override public Clock withZone(ZoneId zone){return this;}
    @Override public Instant instant(){return value.get();}
}
