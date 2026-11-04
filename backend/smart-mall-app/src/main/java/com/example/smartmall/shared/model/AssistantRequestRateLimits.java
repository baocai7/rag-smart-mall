package com.example.smartmall.shared.model;

/** HTTP requests in a Redis UTC hour; guest peers and authenticated users have separate ledgers. */
public record AssistantRequestRateLimits(int guestRequestsPerHour, int userRequestsPerHour) {
    public AssistantRequestRateLimits {
        if (guestRequestsPerHour < 1 || guestRequestsPerHour > 10_000
                || userRequestsPerHour <= guestRequestsPerHour || userRequestsPerHour > 100_000) {
            throw new IllegalArgumentException("Guest requests must be 1..10000 and user requests must be greater, up to 100000.");
        }
    }
}
