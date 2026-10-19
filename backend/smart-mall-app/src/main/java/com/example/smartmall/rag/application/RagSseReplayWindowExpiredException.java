package com.example.smartmall.rag.application;

/** The requested event is no longer present in the bounded Redis replay window. */
public class RagSseReplayWindowExpiredException extends RuntimeException {
    private static final long serialVersionUID = 1L;
}
