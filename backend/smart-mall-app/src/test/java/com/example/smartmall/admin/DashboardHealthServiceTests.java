// 声明工作台健康摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.*;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：处理业务时间、时区及有效期。
import java.time.*;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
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

// 覆盖工作台健康摘要的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DashboardHealthServiceTests {
    // 创建健康快照查询端口的模拟对象，用于隔离依赖并控制测试输入。
    final AdminHealthSnapshotPort port=mock(AdminHealthSnapshotPort.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得按当前业务参数计算或拼接得到的值，保存为可注入时钟供后续使用。
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T14:00:00Z"),ZoneOffset.UTC);
    // 取得工作台健康摘要对象，保存为工作台健康摘要应用服务供后续使用。
    final DashboardHealthService service=new DashboardHealthService(port,clock,principals);
    // 取得CurrentPrincipal对象，保存为admin供后续使用。
    final CurrentPrincipal admin=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("health:read"));
    // models。
    Map<String,AdminHealthSnapshotPort.ModelSnapshot> models() { return Map.of("chat",new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED","private-model",null),"embedding",new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED","private-model",768)); }

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 准备工作台健康摘要测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void setUp() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(admin));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true);
    }

    // 验证工作角色和该业务完整权限必须同时满足，高权限角色不能隐式代替其他工作角色。
    @Test void bothDatabaseRoleAndPermissionAreRequiredBeforeAnyProbe() {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(null)).isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(new CurrentPrincipal(7,Set.of("CUSTOMER_SERVICE"),Set.of("health:read")))).isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of()))).isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(port);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(principals);
    }
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void onlyFixedStatusesAreExposedAndModelsAreNeverMarkedHealthy() {
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP","secret-provider-url","private-detail"),models()));
        // 取得读取工作台健康摘要并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UP");assertThat(result.degraded()).isFalse();
        // 断言实际值等于预期 clock.instant()，核对当前场景的业务结果。
        assertThat(result.checkedAt()).isEqualTo(clock.instant());assertThat(result.infrastructure()).hasSize(4);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(result.models().values()).allMatch(m->m.probeStatus().equals("NOT_PROBED"));
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(result.toString()).doesNotContain("private","secret-provider-url","768");verify(port,never()).taskSnapshot();
    }
    // 回归场景 missingDisabledOrUnrecognizedIndicatorsRemainUnknown：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    @Test void missingDisabledOrUnrecognizedIndicatorsRemainUnknown() {
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","private-exception"),null));
        // 取得读取工作台健康摘要并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UNKNOWN");assertThat(result.degraded()).isTrue();
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.infrastructure()).containsEntry("redis","UNKNOWN").containsEntry("search","UNKNOWN").containsEntry("objectStorage","UNKNOWN");
        // 断言实际值等于预期 "UNKNOWN"，核对当前场景的业务结果。
        assertThat(result.models().get("chat").configuration()).isEqualTo("UNKNOWN");assertThat(result.toString()).doesNotContain("private-exception");
    }
    // 回归场景 aggregateAndIndividualFailuresCannotBeHiddenByOtherUpComponents：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    @Test void aggregateAndIndividualFailuresCannotBeHiddenByOtherUpComponents() {
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","DOWN"),models()));
        // 断言实际值等于预期 "DOWN"，核对当前场景的业务结果。
        assertThat(service.read(admin).status()).isEqualTo("DOWN");
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("OUT_OF_SERVICE",Map.of(),models()));
        // 断言实际值等于预期 "OUT_OF_SERVICE"，核对当前场景的业务结果。
        assertThat(service.read(admin).status()).isEqualTo("OUT_OF_SERVICE");
    }
    // 回归场景 snapshotFailureOrNullProducesUnavailableInsteadOfHealthyOrZero：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    @Test void snapshotFailureOrNullProducesUnavailableInsteadOfHealthyOrZero() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(port.snapshot()).thenThrow(new IllegalStateException("private-key synthetic-upstream-body"));
        // 取得读取工作台健康摘要并组织返回快照的结果，保存为failure供后续使用。
        var failure=service.read(admin);assertThat(failure.status()).isEqualTo("UNAVAILABLE");assertThat(failure.errorCode()).isEqualTo("ERR-009");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(failure.infrastructure().values()).containsOnly("UNAVAILABLE");assertThat(failure.toString()).doesNotContain("private-key","synthetic-upstream-body");
        // 断言实际值等于预期 "UNAVAILABLE"，核对当前场景的业务结果。
        doReturn(null).when(port).snapshot();assertThat(service.read(admin).status()).isEqualTo("UNAVAILABLE");
    }
    // 验证模型已配置不代表提供方已通过运行时探测。
    @Test void modelConfigurationDoesNotClaimRuntimeProviderVerification() {
        // 取得ModelSnapshot对象，保存为configured供后续使用。
        var configured=new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED","synthetic-secret-model",null);
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP",Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP"),Map.of("chat",configured)));
        // 取得读取工作台健康摘要并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read(admin);assertThat(result.status()).isEqualTo("UP");assertThat(result.degraded()).isTrue();
        // 断言实际值等于预期 "NOT_CONFIGURED"，核对当前场景的业务结果。
        assertThat(result.models().get("chat").configuration()).isEqualTo("NOT_CONFIGURED");
        // 断言实际值等于预期 "NOT_PROBED"，核对当前场景的业务结果。
        assertThat(result.models().get("embedding").probeStatus()).isEqualTo("NOT_PROBED");
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void currentDatabaseRevocationStopsHealthBeforeSnapshot() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void snapshotThenCurrentGrantRevocationWithholdsHealth() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.snapshot()).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 构造并返回管理端组件健康与失败任务快照对象，字段按下方实参组织。
            return new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP","redis","UP","elasticsearch","UP","minio","UP"), models());
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        // 验证读取工作台健康摘要快照已按预期执行。
        verify(port).snapshot();
    }

    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void snapshotThenIdentityChangeWithholdsHealth() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of("PLATFORM_ADMIN"), Set.of("health:read"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.snapshot()).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 构造并返回管理端组件健康与失败任务快照对象，字段按下方实参组织。
            return new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP"), models());
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(port.mayRead(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void snapshotThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对读取工作台健康摘要快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("db","UP"), models()));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证读取工作台健康摘要快照已按预期执行。
        verify(port).snapshot();
    }

    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void absentAuthenticationDuringCurrentCheckStopsHealthBeforeSnapshot() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
    }

    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorIdentityMismatchStopsHealthBeforeSnapshot() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of("PLATFORM_ADMIN"), Set.of("health:read"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(anyLong())).thenReturn(true);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.read(admin), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
    }

    // 执行被测操作，并断言抛出的 API 业务错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
