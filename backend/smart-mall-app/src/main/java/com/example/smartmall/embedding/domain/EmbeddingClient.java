package com.example.smartmall.embedding.domain;

import java.util.List;

/** Provider-neutral boundary for batch text embeddings. */
public interface EmbeddingClient {

    List<EmbeddingVector> embed(List<String> texts);

    /** Maximum input count accepted by one provider request. */
    default int maxBatchSize() {
        return 10;
    }
}
