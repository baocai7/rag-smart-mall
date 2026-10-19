package com.example.smartmall.rag.domain;

import java.util.Optional;

/** Read-only port for the currently approved prompt version. */
public interface RagPromptVersionRepository {

    Optional<RagPromptVersion> findActiveByTemplateCode(String templateCode);
}
