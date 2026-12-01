// 声明工作台指标所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyBoolean：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyBoolean;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 anySet：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anySet;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 DashboardService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardService;
// 引入 DashboardMetric：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardMetric;
// 引入 DashboardRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 AtomicBoolean：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicLong;
// 引入 BeforeEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessResourceFailureException;

// 覆盖工作台指标的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DashboardServiceTests {
    // 创建工作台指标数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final DashboardRepository repository = mock(DashboardRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得工作台指标对象，保存为工作台指标应用服务供后续使用。
    final DashboardService service = new DashboardService(repository, principals);
    // 取得CurrentPrincipal对象，保存为product供后续使用。
    final CurrentPrincipal product = new CurrentPrincipal(7, Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"));
    // 取得CurrentPrincipal对象，保存为support供后续使用。
    final CurrentPrincipal support = new CurrentPrincipal(7, Set.of("CUSTOMER_SERVICE"), Set.of("cs-conversation:read"));
    // 取得CurrentPrincipal对象，保存为combined供后续使用。
    final CurrentPrincipal combined = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN", "FULFILLMENT_OPERATOR"),
            // 传入Set经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
            Set.of("fulfillment:manage", "health:read"));

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 准备工作台指标测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void setUp() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(product));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void requiresBothWorkRoleAndPermissionAndOmitsForeignRepositoryResults() {
        // 取得Set经 of 处理得到的业务值，保存为经数据库当前授权筛出的指标供后续使用。
        var allowed = Set.of(DashboardMetric.CATALOG_REVIEW);
        // 设定模拟依赖对统计s的返回值，准备当前场景所需前提。
        when(repository.counts(allowed, 7, false)).thenReturn(Map.of(DashboardMetric.CATALOG_REVIEW, 2L,
                // 传入当前表达式确定的业务值、99L，按上方方法或记录构造器的参数顺序绑定。
                DashboardMetric.PLATFORM_ALERTS, 99L));
        // 取得读取工作台指标并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result = service.read(product);
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.metrics()).extracting(DashboardService.Metric::code).containsExactly("CATALOG_REVIEW");
        // 断言实际值等于预期 2，核对当前场景的业务结果。
        assertThat(result.metrics().getFirst().count()).isEqualTo(2);
        // 断言当前业务条件不成立。
        assertThat(result.degraded()).isFalse();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void customerOrRevokedWorkPermissionCannotReadAnyCounts() {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.read(new CurrentPrincipal(7, Set.of("CUSTOMER"), Set.of("catalog:manage"))))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.read(new CurrentPrincipal(7, Set.of("PRODUCT_OPERATOR"), Set.of())))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).mayRead(anyLong(), anySet());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void databaseFailureIsExplicitlyUnknownAndNeverZero() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(support));
        // 设定模拟依赖对统计s的返回值，准备当前场景所需前提。
        when(repository.counts(Set.of(DashboardMetric.SUPPORT_ACTIVE), 7, false))
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("sensitive-internal-database-detail"));
        // 取得读取工作台指标并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result = service.read(support);
        // 断言当前业务条件成立。
        assertThat(result.degraded()).isTrue();
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(result.metrics().getFirst().count()).isNull();
        // 断言实际值等于预期 "UNAVAILABLE"，核对当前场景的业务结果。
        assertThat(result.metrics().getFirst().status()).isEqualTo("UNAVAILABLE");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(result.toString()).doesNotContain("sensitive-internal");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 explicitCombinedAdminFulfillmentRoleGetsGlobalScopeAndMissingMetricDegradesOnlyItself：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void explicitCombinedAdminFulfillmentRoleGetsGlobalScopeAndMissingMetricDegradesOnlyItself() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(combined));
        // 取得Set经 of 处理得到的业务值，保存为工作台指标结果列表供后续使用。
        var metrics = Set.of(DashboardMetric.FULFILLMENT_WAITING, DashboardMetric.PLATFORM_ALERTS);
        // 设定模拟依赖对统计s的返回值，准备当前场景所需前提。
        when(repository.counts(metrics, 7, true)).thenReturn(Map.of(DashboardMetric.FULFILLMENT_WAITING, 3L));
        // 取得读取工作台指标并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result = service.read(combined);
        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat(result.metrics()).hasSize(2);
        // 断言实际值等于预期 3，核对当前场景的业务结果。
        assertThat(result.metrics().getFirst().count()).isEqualTo(3);
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(result.metrics().getLast().count()).isNull();
        // 断言当前业务条件成立。
        assertThat(result.degraded()).isTrue();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsCountsBeforeQuery() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 warmClaimedAdminMetricDroppedWhenCurrentDatabaseNoLongerGrantsIt：确认被禁止的依赖调用没有发生。
    void warmClaimedAdminMetricDroppedWhenCurrentDatabaseNoLongerGrantsIt() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(combined));
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(invocation -> {
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @SuppressWarnings("unchecked")
            // 取得invocation经 getArgument 处理得到的业务值，保存为工作台指标结果列表供后续使用。
            Set<DashboardMetric> metrics = invocation.getArgument(1);
            // 返回当前格式、状态、成员或数量检查的布尔判定。
            return metrics.equals(Set.of(DashboardMetric.FULFILLMENT_WAITING));
        });
        // 设定模拟依赖对统计s的返回值，准备当前场景所需前提。
        when(repository.counts(Set.of(DashboardMetric.FULFILLMENT_WAITING), 7, true))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(Map.of(DashboardMetric.FULFILLMENT_WAITING, 2L));
        // 取得读取工作台指标并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result = service.read(combined);
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.metrics()).extracting(DashboardService.Metric::code).containsExactly("FULFILLMENT_WAITING");
        // 断言实际值等于预期 2，核对当前场景的业务结果。
        assertThat(result.metrics().getFirst().count()).isEqualTo(2);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(eq(Set.of(DashboardMetric.FULFILLMENT_WAITING, DashboardMetric.PLATFORM_ALERTS)), anyLong(), anyBoolean());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void countsThenCurrentGrantRevocationWithholdsCounts() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回Map经 of 处理得到的业务值。
            return Map.of(DashboardMetric.CATALOG_REVIEW, 2L);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        // 验证统计s已按预期执行。
        verify(repository).counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void countsThenIdentityChangeWithholdsCounts() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false)).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回Map经 of 处理得到的业务值。
            return Map.of(DashboardMetric.CATALOG_REVIEW, 2L);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void currentAuthorizationDependencyFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.mayRead(eq(7L), anySet())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void countsThenAuthorizationDependencyFailureIsUnavailable() {
        // currentlyGranted + authorize succeed; recheck then fails with a dependency outage
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true, true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对统计s的返回值，准备当前场景所需前提。
        when(repository.counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(Map.of(DashboardMetric.CATALOG_REVIEW, 2L));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证统计s已按预期执行。
        verify(repository).counts(Set.of(DashboardMetric.CATALOG_REVIEW), 7, false);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationDuringCurrentCheckStopsCountsBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    void actorIdentityMismatchStopsCountsBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of("PRODUCT_OPERATOR"), Set.of("catalog:manage"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(product), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).counts(any(), anyLong(), anyBoolean());
    }

    // 执行被测操作，并断言抛出的 API 业务错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
