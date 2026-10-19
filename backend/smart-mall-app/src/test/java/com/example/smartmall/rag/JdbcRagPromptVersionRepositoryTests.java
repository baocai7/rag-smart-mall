package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.infrastructure.JdbcRagPromptVersionRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcRagPromptVersionRepositoryTests {

    @Test
    void readsOnlyEnabledTemplateAndActiveVersion() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        RagPromptVersion version = new RagPromptVersion(11L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 2,
                "approved prompt");
        when(jdbcTemplate.query(anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<RagPromptVersion>>any(),
                eq(RagPromptVersion.SHOPPING_RAG_TEMPLATE))).thenReturn(List.of(version));
        JdbcRagPromptVersionRepository repository = new JdbcRagPromptVersionRepository(jdbcTemplate);

        assertThat(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                .containsSame(version);
        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sql.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<RagPromptVersion>>any(),
                eq(RagPromptVersion.SHOPPING_RAG_TEMPLATE));
        assertThat(sql.getValue()).contains("t.status = 'ENABLED'")
                .contains("v.status = 'ACTIVE'")
                .contains("v.template_id = t.id");
    }
}
