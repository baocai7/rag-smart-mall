package com.example.smartmall.shared.model;

/** Checks a new model-capable HTTP request, never history, GET replay or a pure confirmation. */
@FunctionalInterface
public interface AssistantRequestRateGate {
    void check(String peerAddress);
    static AssistantRequestRateGate allowAll() { return ignored -> { }; }
}
