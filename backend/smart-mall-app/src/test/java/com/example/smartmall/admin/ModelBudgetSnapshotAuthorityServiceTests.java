// 声明模型预算使用快照所在的 Java 包，限定该类型在模块中的分层位置。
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
// 引入 verifyNoInteractions：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 ModelBudgetSnapshotService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.ModelBudgetSnapshotService;
// 引入 ModelBudgetSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.ModelBudgetSettingsRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ModelCallBudgetSnapshot：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 ModelCallBudgetStatusPort：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 AtomicBoolean：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicLong;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 QueryTimeoutException：识别数据库访问失败与约束冲突。
import org.springframework.dao.QueryTimeoutException;

// 覆盖模型预算使用快照的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class ModelBudgetSnapshotAuthorityServiceTests {
    // 约定 SNAPSHOT：模型预算使用快照使用的固定参数，集中约束 SNAPSHOT 的取值。
    static final ModelCallBudgetSnapshot SNAPSHOT = new ModelCallBudgetSnapshot(
            // 传入2、一、3、零、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
            2, 1, 3, 0, Instant.parse("2026-11-02T12:00:00Z"));
    // 创建状态编码的模拟对象，用于隔离依赖并控制测试输入。
    final ModelCallBudgetStatusPort status = mock(ModelCallBudgetStatusPort.class);
    // 创建模型调用预算配置数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final ModelBudgetSettingsRepository repository = mock(ModelBudgetSettingsRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得模型预算使用快照对象，保存为模型预算使用快照应用服务供后续使用。
    final ModelBudgetSnapshotService service = new ModelBudgetSnapshotService(status, repository, principals);

    // 准备模型预算使用快照测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void actor() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 传入7、Set经 of 处理得到的业务值、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                7, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true);
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(status.snapshot()).thenReturn(SNAPSHOT);
    }

    // 执行被测操作并核对 API 异常类型与业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void missingPrincipalIsUnauthorizedBeforeSnapshot() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(status, repository);
    }

    // 验证伪造的角色或权限声明不能替代当前数据库授权。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        // 构造或设置当前测试身份。
        actor();
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(status);
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void stillGrantedSnapshotSucceeds() {
        // 构造或设置当前测试身份。
        actor();
        // 断言实际值等于预期 SNAPSHOT，核对当前场景的业务结果。
        assertThat(service.read()).isEqualTo(SNAPSHOT);
        // 验证读取模型预算使用快照快照已按预期执行。
        verify(status).snapshot();
        // 验证按数据库中当前用户、角色及权限关系核实管理权限已按预期执行。
        verify(repository, org.mockito.Mockito.atLeast(2)).mayManage(7);
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void snapshotThenCurrentGrantRevocationIsDenied() {
        // 构造或设置当前测试身份。
        actor();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(status.snapshot()).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回SNAPSHOT。
            return SNAPSHOT;
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.ACCESS_DENIED);
    }

    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void snapshotThenIdentityChangeIsDenied() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 传入记录 ID中的get、Set经 of 处理得到的业务值、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(status.snapshot()).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回SNAPSHOT。
            return SNAPSHOT;
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.ACCESS_DENIED);
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 构造或设置当前测试身份。
        actor();
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.mayManage(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(status, never()).snapshot();
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void snapshotDatabaseFailureIsUnavailable() {
        // 构造或设置当前测试身份。
        actor();
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(status.snapshot()).thenThrow(new QueryTimeoutException("synthetic"));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(service::read, ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
}
