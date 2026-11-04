package com.example.smartmall.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.mcp.application.McpToolRegistryService;
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class McpToolRegistryServiceTests {
    private final McpToolRegistryRepository repository = mock(McpToolRegistryRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final McpToolRegistryService service = new McpToolRegistryService(repository, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
    }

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
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findActive(eq("CUSTOMER-SERVICE"));
        verify(repository, never()).findActive(eq("customer-service"));
    }

    @Test
    void absentAuthenticationStopsListBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.list(null), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findActive(isNull());
    }

    @Test
    void currentDatabaseRevocationStopsListBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActive(isNull());
    }

    @Test
    void listReadThenCurrentGrantRevocationWithholdsTools() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findActive(isNull())).thenAnswer(i -> {
            after.set(true);
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
        verify(repository).findActive(isNull());
    }

    @Test
    void listReadThenIdentityChangeWithholdsTools() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findActive(isNull())).thenAnswer(i -> {
            id.set(8);
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findActive(isNull())).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER")));
        assertCode(() -> service.list(null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findActive(isNull());
    }

    @Test
    void roleFilterReadThenCurrentGrantRevocationWithholdsTools() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findActive("CUSTOMER")).thenAnswer(i -> {
            after.set(true);
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        assertCode(() -> service.list("customer"), ErrorCode.ACCESS_DENIED);
        verify(repository).findActive("CUSTOMER");
    }

    @Test
    void currentDatabaseRevocationStopsRoleFilterBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.list("CUSTOMER"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActive("CUSTOMER");
    }

    private McpToolRegistryEntry row(long id, String code, String role) {
        return new McpToolRegistryEntry(id, code, code, "description", true, "ENABLED", 1,
                "{}", "{}", "ENDPOINT", 3000, 0, 1, 0, "{}", role);
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
