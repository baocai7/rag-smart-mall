package com.example.smartmall.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.mcp.application.McpToolRegistryService;
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

class McpToolRegistryServiceTests {
    private final McpToolRegistryRepository repository = mock(McpToolRegistryRepository.class);
    private final McpToolRegistryService service = new McpToolRegistryService(repository);

    @Test
    void aggregatesAuthorizedRolesForEachActiveTool() {
        when(repository.findActive(null)).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER"),
                row(1, "getOrderStatus", "PLATFORM_ADMIN"), row(2, "estimateDelivery", null)));

        var tools = service.list(null);

        assertThat(tools).hasSize(2);
        assertThat(tools.getFirst().roleCodes()).containsExactly("CUSTOMER", "PLATFORM_ADMIN");
        assertThat(tools.get(1).roleCodes()).isEmpty();
        verify(repository).findActive(null);
    }

    @Test
    void normalizesRoleFilterBeforeRepositoryAccess() {
        when(repository.findActive("CUSTOMER_SERVICE")).thenReturn(List.of());

        assertThat(service.list(" customer_service ")).isEmpty();

        verify(repository).findActive(eq("CUSTOMER_SERVICE"));
    }

    @Test
    void rejectsMalformedRoleFilter() {
        assertThatThrownBy(() -> service.list("customer-service"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("roleCode");
    }

    private McpToolRegistryEntry row(long id, String code, String role) {
        return new McpToolRegistryEntry(id, code, code, "description", true, "ENABLED", 1,
                "{}", "{}", "ENDPOINT", 3000, 0, 1, 0, "{}", role);
    }
}
