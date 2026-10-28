package com.example.smartmall.shared.model;

/** Limits count HTTP attempts, including retries; zero blocks new attempts. */
public record ModelCallBudgetLimits(int chatCalls, int embeddingCalls) {
    public ModelCallBudgetLimits {
        if (chatCalls < 0 || chatCalls > 1_000_000 || embeddingCalls < 0 || embeddingCalls > 1_000_000) {
            throw new IllegalArgumentException("Daily model call limits must be between 0 and 1000000.");
        }
    }
}
