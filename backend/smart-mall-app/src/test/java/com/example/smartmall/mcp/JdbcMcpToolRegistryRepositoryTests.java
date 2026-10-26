package com.example.smartmall.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
import com.example.smartmall.mcp.infrastructure.JdbcMcpToolRegistryRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcMcpToolRegistryRepositoryTests {
    @Test
    void readsEnabledToolsAndOnlyActiveVersionsWithRoleFilter() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<McpToolRegistryEntry>>any(),
                eq("CUSTOMER"), eq("CUSTOMER"))).thenReturn(List.of());
        JdbcMcpToolRegistryRepository repository = new JdbcMcpToolRegistryRepository(jdbc);

        assertThat(repository.findActive("CUSTOMER")).isEmpty();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), org.mockito.ArgumentMatchers.<RowMapper<McpToolRegistryEntry>>any(),
                eq("CUSTOMER"), eq("CUSTOMER"));
        assertThat(sql.getValue()).contains("t.status = 'ENABLED'")
                .contains("v.status = 'ACTIVE'")
                .contains("ai_mcp_tool_role")
                .contains("r.role_code = ?")
                .contains("ORDER BY t.tool_code");
    }
}
