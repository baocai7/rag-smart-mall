package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagPromptVersionService;
import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RagPromptVersionServiceTests {

    @Test
    void returnsDatabaseActiveShoppingPrompt() {
        RagPromptVersionRepository repository = mock(RagPromptVersionRepository.class);
        RagPromptVersion version = new RagPromptVersion(11L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 2,
                "approved prompt");
        when(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                .thenReturn(Optional.of(version));

        assertThat(new RagPromptVersionService(repository).activeShoppingRag()).isSameAs(version);
    }

    @Test
    void failsClosedWhenNoActiveShoppingPromptExists() {
        RagPromptVersionRepository repository = mock(RagPromptVersionRepository.class);
        when(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> new RagPromptVersionService(repository).activeShoppingRag())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Active shopping prompt is unavailable.");
    }
}
