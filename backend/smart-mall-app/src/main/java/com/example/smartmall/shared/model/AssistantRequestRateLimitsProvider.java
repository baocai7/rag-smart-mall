package com.example.smartmall.shared.model;

@FunctionalInterface
public interface AssistantRequestRateLimitsProvider {
    AssistantRequestRateLimits current();
}
