// 声明Health所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AdminHealthService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthService;
// 引入 AdminHealthSnapshotPort：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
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

// 覆盖Health的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminHealthServiceTests {
    // 创建健康快照查询端口的模拟对象，用于隔离依赖并控制测试输入。
    private final AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得Health对象，保存为Health应用服务供后续使用。
    private final AdminHealthService service = new AdminHealthService(port, principals);

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 准备Health测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void setUp() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true);
        // 设定模拟依赖对读取Health快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(snapshot());
        // 设定模拟依赖对taskSnapshot的返回值，准备当前场景所需前提。
        when(port.taskSnapshot()).thenReturn(new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of()));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsHealthBeforeSnapshot() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).taskSnapshot();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsHealthBeforeSnapshot() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).snapshot();
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(port, never()).taskSnapshot();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void snapshotThenCurrentGrantRevocationWithholdsHealth() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.snapshot()).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回当前表达式确定的业务值。
            return snapshot();
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.ACCESS_DENIED);
        // 验证读取Health快照已按预期执行。
        verify(port).snapshot();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void taskSnapshotThenCurrentGrantRevocationWithholdsHealth() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.taskSnapshot()).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 构造并返回TaskSnapshot对象，字段按下方实参组织。
            return new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.ACCESS_DENIED);
        // 验证taskSnapshot已按预期执行。
        verify(port).taskSnapshot();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void healthReadThenIdentityChangeWithholdsHealth() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(port.taskSnapshot()).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 构造并返回TaskSnapshot对象，字段按下方实参组织。
            return new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void healthReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证taskSnapshot已按预期执行。
        verify(port).taskSnapshot();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void missingTaskSnapshotIsEmptyAfterCurrentAuthorization() {
        // 设定模拟依赖对taskSnapshot的返回值，准备当前场景所需前提。
        when(port.taskSnapshot()).thenReturn(null);
        // 取得读取Health并组织返回快照的结果，保存为bundle供后续使用。
        var bundle = service.read();
        // 断言实际值等于预期 "UP"，核对当前场景的业务结果。
        assertThat(bundle.snapshot().status()).isEqualTo("UP");
        // 断言没有命中记录或结果集合为空。
        assertThat(bundle.tasks().queues()).isEmpty();
        // 断言没有命中记录或结果集合为空。
        assertThat(bundle.tasks().failedTasks()).isEmpty();
    }

    // 读取Health快照。
    private AdminHealthSnapshotPort.AdminHealthSnapshot snapshot() {
        // 构造并返回管理端组件健康与失败任务快照对象，字段按下方实参组织。
        return new AdminHealthSnapshotPort.AdminHealthSnapshot(
                // 传入约定的文本或状态常量、Map经 of 处理得到的业务值、Map中的of，按上方方法或记录构造器的参数顺序绑定。
                "UP", Map.of("application", "UP"), Map.of());
    }

    // 执行被测操作，并断言抛出的 API 业务错误码。
    private void assertCode(ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(service::read).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
