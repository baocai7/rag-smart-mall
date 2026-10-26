package com.example.smartmall.rag.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;

/** Validated input for the POST SSE assistant boundary. */
public record ChatStreamRequest(
        @NotBlank @Pattern(regexp = "[0-9A-HJKMNP-TV-Z]{26}") String sessionId,
        @NotBlank @Size(max = 4_000) String message,
        @Pattern(regexp = "[1-9][0-9]{0,19}") String productId,
        @Size(max = 2_000) String constraints,
        @Valid GuideTurnRequest guideTurn) {
    public ChatStreamRequest(String sessionId,String message,String productId,String constraints) {
        this(sessionId,message,productId,constraints,null);
    }
    public record GuideTurnRequest(
            @NotBlank @Pattern(regexp="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String requestId,
            @NotBlank @Pattern(regexp="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String expectedRevision) { }
}
