// 声明 com.example.smartmall.mcp 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.mcp;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 静态引入 anyLong，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.anyLong;
// 静态引入 eq，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.eq;
// 静态引入 isNull，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.isNull;
// 静态引入 mock，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mock;
// 静态引入 never，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.never;
// 静态引入 verify，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.verify;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 McpToolRegistryService，用于项目内模块类型。
import com.example.smartmall.mcp.application.McpToolRegistryService;
// 引入 McpToolRegistryEntry，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
// 引入 McpToolRegistryRepository，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 AtomicBoolean，用于集合、空值包装或通用工具。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong，用于集合、空值包装或通用工具。
import java.util.concurrent.atomic.AtomicLong;
// 引入 BeforeEach，用于JUnit 测试生命周期。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;

// 验证 McpToolRegistryService 的实现、边界和失败处理；下方用例给出具体场景。
class McpToolRegistryServiceTests {
    // 初始化数据访问接口（McpToolRegistryRepository），保存当前对象需要的状态。
    private final McpToolRegistryRepository repository = mock(McpToolRegistryRepository.class);
    // 初始化当前身份提供器（CurrentPrincipalProvider），保存当前对象需要的状态。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 初始化业务服务（McpToolRegistryService），保存当前对象需要的状态。
    private final McpToolRegistryService service = new McpToolRegistryService(repository, principals);

    // 在每个测试用例前准备独立的测试状态。
    @BeforeEach
    // 在每个测试前准备被测对象及依赖桩，隔离测试之间的状态。
    void setUp() {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 配置依赖桩返回指定结果：when(repository.mayManage(7)).thenReturn(true)。
        when(repository.mayManage(7)).thenReturn(true);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证同一有效工具的授权角色被聚合到一条结果中。
    void aggregatesAuthorizedRolesForEachActiveTool() {
        // 配置依赖桩返回指定结果：when(repository.findActive(null)).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER"),。
        when(repository.findActive(null)).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER"),
                // 构造一条工具注册数据库查询行的测试样例。
                row(1, "getOrderStatus", "PLATFORM_ADMIN"), row(2, "estimateDelivery", null)));

        // 计算tools（var）：`service.list(null)`。
        var tools = service.list(null);

        // 开始校验实际结果 tools).hasSize(2)，后续链式断言给出期望。
        assertThat(tools).hasSize(2);
        // 开始校验实际结果 tools.getFirst().roleCodes()).containsExactly("CUSTOMER", "PLATFORM_ADMIN")，后续链式断言给出期望。
        assertThat(tools.getFirst().roleCodes()).containsExactly("CUSTOMER", "PLATFORM_ADMIN");
        // 开始校验实际结果 tools.get(1).roleCodes()).isEmpty()，后续链式断言给出期望。
        assertThat(tools.get(1).roleCodes()).isEmpty();
        // 核对模拟依赖的调用及次数：verify(repository).findActive(null)。
        verify(repository).findActive(null);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证角色筛选在访问数据库前完成规范化。
    void normalizesRoleFilterBeforeRepositoryAccess() {
        // 配置依赖桩返回指定结果：when(repository.findActive("CUSTOMER_SERVICE")).thenReturn(List.of())。
        when(repository.findActive("CUSTOMER_SERVICE")).thenReturn(List.of());

        // 开始校验实际结果 service.list(" customer_service ")).isEmpty()，后续链式断言给出期望。
        assertThat(service.list(" customer_service ")).isEmpty();

        // 核对模拟依赖的调用及次数：verify(repository).findActive(eq("CUSTOMER_SERVICE"))。
        verify(repository).findActive(eq("CUSTOMER_SERVICE"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证格式非法的角色筛选被拒绝。
    void rejectsMalformedRoleFilter() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list("customer-service"))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(ApiException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("roleCode");
        // 核对模拟依赖的调用及次数：verify(repository, never()).mayManage(anyLong())。
        verify(repository, never()).mayManage(anyLong());
        // 核对模拟依赖的调用及次数：verify(repository, never()).findActive(eq("CUSTOMER-SERVICE"))。
        verify(repository, never()).findActive(eq("CUSTOMER-SERVICE"));
        // 核对模拟依赖的调用及次数：verify(repository, never()).findActive(eq("customer-service"))。
        verify(repository, never()).findActive(eq("customer-service"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缺少身份时不执行工具列表查询。
    void absentAuthenticationStopsListBeforeQuery() {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.empty())。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(null), ErrorCode.UNAUTHORIZED);
        // 核对模拟依赖的调用及次数：verify(repository, never()).findActive(isNull())。
        verify(repository, never()).findActive(isNull());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证数据库当前授权已撤销时不执行工具查询。
    void currentDatabaseRevocationStopsListBeforeQuery() {
        // 配置依赖桩返回指定结果：when(repository.mayManage(7)).thenReturn(false)。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
        // 核对模拟依赖的调用及次数：verify(repository, never()).findActive(isNull())。
        verify(repository, never()).findActive(isNull());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证读取工具后、返回前撤权时不返回工具内容。
    void listReadThenCurrentGrantRevocationWithholdsTools() {
        // 创建after（var），初始化参数见当前表达式。
        var after = new AtomicBoolean();
        // 为依赖调用设置当前测试需要的行为。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 为依赖调用设置当前测试需要的行为。
        when(repository.findActive(isNull())).thenAnswer(i -> {
            // 通过 `after.set(true)` 完成当前依赖调用或数据转换。
            after.set(true);
            // 返回 `List.of(row(1, "getOrderStatus", "CUSTOMER"))`，作为当前方法的处理结果。
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
        // 核对模拟依赖的调用及次数：verify(repository).findActive(isNull())。
        verify(repository).findActive(isNull());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证工具读取期间身份切换时拒绝返回结果。
    void listReadThenIdentityChangeWithholdsTools() {
        // 创建id（var），初始化参数见当前表达式。
        var id = new AtomicLong(7);
        // 为依赖调用设置当前测试需要的行为。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 配置依赖桩返回指定结果：when(repository.mayManage(anyLong())).thenReturn(true)。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 为依赖调用设置当前测试需要的行为。
        when(repository.findActive(isNull())).thenAnswer(i -> {
            // 通过 `id.set(8)` 完成当前依赖调用或数据转换。
            id.set(8);
            // 返回 `List.of(row(1, "getOrderStatus", "CUSTOMER"))`，作为当前方法的处理结果。
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(null), ErrorCode.ACCESS_DENIED);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证最终授权复查的依赖故障转换为不可用响应。
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 配置依赖桩返回指定结果：when(repository.mayManage(7)).thenReturn(true)。
        when(repository.mayManage(7)).thenReturn(true)
                // 配置依赖桩抛出指定异常，用于验证故障分支。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 配置依赖桩返回指定结果：when(repository.findActive(isNull())).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER")))。
        when(repository.findActive(isNull())).thenReturn(List.of(row(1, "getOrderStatus", "CUSTOMER")));
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对模拟依赖的调用及次数：verify(repository).findActive(isNull())。
        verify(repository).findActive(isNull());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证按角色筛选查询也会在最终撤权后拦截返回。
    void roleFilterReadThenCurrentGrantRevocationWithholdsTools() {
        // 创建after（var），初始化参数见当前表达式。
        var after = new AtomicBoolean();
        // 为依赖调用设置当前测试需要的行为。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 为依赖调用设置当前测试需要的行为。
        when(repository.findActive("CUSTOMER")).thenAnswer(i -> {
            // 通过 `after.set(true)` 完成当前依赖调用或数据转换。
            after.set(true);
            // 返回 `List.of(row(1, "getOrderStatus", "CUSTOMER"))`，作为当前方法的处理结果。
            return List.of(row(1, "getOrderStatus", "CUSTOMER"));
        });
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list("customer"), ErrorCode.ACCESS_DENIED);
        // 核对模拟依赖的调用及次数：verify(repository).findActive("CUSTOMER")。
        verify(repository).findActive("CUSTOMER");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证当前授权撤销时，角色筛选请求也不会读取工具数据。
    void currentDatabaseRevocationStopsRoleFilterBeforeQuery() {
        // 配置依赖桩返回指定结果：when(repository.mayManage(7)).thenReturn(false)。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list("CUSTOMER"), ErrorCode.ACCESS_DENIED);
        // 核对模拟依赖的调用及次数：verify(repository, never()).findActive("CUSTOMER")。
        verify(repository, never()).findActive("CUSTOMER");
    }

    // 构造一条工具注册数据库查询行的测试样例。
    private McpToolRegistryEntry row(long id, String code, String role) {
        // 创建并返回 McpToolRegistryEntry 结果，字段值由当前表达式给出。
        return new McpToolRegistryEntry(id, code, code, "description", true, "ENABLED", 1,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "{}", "{}", "ENDPOINT", 3000, 0, 1, 0, "{}", role);
    }

    // 执行被测操作，断言抛出的业务异常携带预期错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 开始校验实际结果 ((ApiException) error).errorCode()).isEqualTo(code))，后续链式断言给出期望。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
