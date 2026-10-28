package com.example.smartmall.shared.model;

import java.time.Duration;

public interface ChatRequestTimeoutProvider {
    Duration current();
}
