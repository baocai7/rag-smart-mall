package com.example.smartmall.rag.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("smart-mall.rag.concurrency")
public record RagConcurrencyProperties(int maxUserStreams, int maxGuestStreams, int maxModelCalls) {

    public RagConcurrencyProperties {
        maxUserStreams = configuredOrDefault(maxUserStreams, 1, 64, "maxUserStreams");
        maxGuestStreams = configuredOrDefault(maxGuestStreams, 1, 64, "maxGuestStreams");
        maxModelCalls = configuredOrDefault(maxModelCalls, 2, 128, "maxModelCalls");
    }

    private static int configuredOrDefault(int value, int defaultValue, int maximum, String name) {
        int resolved = value == 0 ? defaultValue : value;
        if (resolved < 1 || resolved > maximum) {
            throw new IllegalArgumentException(name + " must be between 1 and " + maximum + ".");
        }
        return resolved;
    }
}
