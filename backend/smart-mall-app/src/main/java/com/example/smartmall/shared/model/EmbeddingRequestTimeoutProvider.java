package com.example.smartmall.shared.model;

import java.time.Duration;

public interface EmbeddingRequestTimeoutProvider {
    Duration current();
}
