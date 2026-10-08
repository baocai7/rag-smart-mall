package com.example.smartmall.mcp.domain;

import java.time.Instant;
import java.time.LocalDate;

public record DeliveryEstimate(
        boolean serviceable,
        LocalDate earliestDate,
        LocalDate latestDate,
        String source,
        Instant timestamp) {
}
