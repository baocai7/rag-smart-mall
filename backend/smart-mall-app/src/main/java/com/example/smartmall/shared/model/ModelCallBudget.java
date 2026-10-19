package com.example.smartmall.shared.model;

/** Reserves one external HTTP attempt. Failed attempts and retries are never refunded. */
@FunctionalInterface
public interface ModelCallBudget {
    void consume(Kind kind);

    enum Kind { CHAT, EMBEDDING }
}
