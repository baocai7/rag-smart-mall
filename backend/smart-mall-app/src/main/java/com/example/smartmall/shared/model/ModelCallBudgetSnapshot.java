package com.example.smartmall.shared.model;

import java.time.Instant;

public record ModelCallBudgetSnapshot(int chatLimit, int chatUsed, int embeddingLimit,
        int embeddingUsed, Instant resetsAt) { }
