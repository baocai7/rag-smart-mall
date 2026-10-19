package com.example.smartmall.faq.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record FaqActionRequest(@NotNull @Min(0) Integer expectedFaqVersion) {
}
