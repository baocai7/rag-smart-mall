package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
import org.springframework.stereotype.Service;

/** Resolves an approved prompt without exposing database details to orchestration. */
@Service
public class RagPromptVersionService implements RagPromptVersionProvider {

    private final RagPromptVersionRepository repository;

    public RagPromptVersionService(RagPromptVersionRepository repository) {
        this.repository = repository;
    }

    @Override
    public RagPromptVersion activeShoppingRag() {
        return repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE)
                .orElseThrow(() -> new IllegalStateException("Active shopping prompt is unavailable."));
    }
}
