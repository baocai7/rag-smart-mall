package com.example.smartmall.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingModelContract;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.embedding.infrastructure.OpenAiCompatibleEmbeddingClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmbeddingContractTests {

    @Test
    void dimensionContractRejectsDifferentProviderDimension() {
        EmbeddingModelContract locked = new EmbeddingModelContract("DASHSCOPE", "text-embedding-v4", 1024);
        assertThrows(EmbeddingDimensionMismatchException.class,
                () -> locked.requireSame(new EmbeddingModelContract("DASHSCOPE", "other", 1536)));
    }

    @Test
    void unconfiguredProviderFailsBeforeNetworkCall() {
        EmbeddingProperties properties = new EmbeddingProperties(
                "", "", "text-embedding-v4", 1024, Duration.ofSeconds(1), 32, 0);
        OpenAiCompatibleEmbeddingClient client = new OpenAiCompatibleEmbeddingClient(
                properties, new ObjectMapper(), HttpClient.newHttpClient(), kind -> { });
        assertThrows(IllegalStateException.class, () -> client.embed(List.of("商品说明")));
    }

    @Test
    void vectorRejectsNonFiniteValues() {
        assertThrows(IllegalArgumentException.class,
                () -> new EmbeddingVector(0, List.of(Double.NaN)));
        assertEquals(2, new EmbeddingVector(0, List.of(0.1, 0.2)).values().size());
    }
}
