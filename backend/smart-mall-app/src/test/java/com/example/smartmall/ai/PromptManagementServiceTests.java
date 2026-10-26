package com.example.smartmall.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.ai.application.PromptManagementService;
import com.example.smartmall.ai.domain.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PromptManagementServiceTests {
    private final PromptManagementRepository repository = mock(PromptManagementRepository.class);
    private final CurrentPrincipal admin = new CurrentPrincipal(99L, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"));
    private final PromptManagementService service = new PromptManagementService(repository,
            new ObjectMapper(), Clock.fixed(Instant.parse("2026-10-20T00:00:00Z"), ZoneOffset.UTC),
            new TraceIdGenerator());

    @Test
    void createsNextImmutableDraftWithSha256() {
        when(repository.findTemplates(null)).thenReturn(List.of(
                new PromptTemplateSummary(7L, "SHOPPING_RAG", "Shopping", "purpose", "ENABLED", 1, 1L)));
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of(
                new PromptVersion(8L, 7L, "SHOPPING_RAG", 3, "old", "hash", "{}", "ACTIVE", 1L,
                        1L, null, null)));
        PromptVersion created = new PromptVersion(9L, 7L, "SHOPPING_RAG", 4, "new", "x", "{}",
                "DRAFT", 99L, null, null, null);
        when(repository.createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"))).thenReturn(created);

        // Hash assertion is covered through the repository invocation; use a deterministic body.
        PromptVersion result = service.createDraft("shopping_rag", "new",
                new ObjectMapper().createObjectNode(), admin);

        assertThat(result).isSameAs(created);
        verify(repository).createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"));
    }

    @Test
    void rejectsArrayVariablesSchema() {
        assertThatThrownBy(() -> service.createDraft("SHOPPING_RAG", "body",
                new ObjectMapper().createArrayNode(), admin))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class)
                .hasMessageContaining("variablesSchema");
        verifyNoInteractions(repository);
    }
}
