package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagPromptVersion;

@FunctionalInterface
public interface RagPromptVersionProvider {

    RagPromptVersion activeShoppingRag();
}
