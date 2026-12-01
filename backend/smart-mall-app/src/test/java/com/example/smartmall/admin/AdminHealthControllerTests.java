// 声明Health所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AdminHealthController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminHealthController;
// 引入 AdminHealthResponse：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminHealthResponse;
// 引入 AdminHealthService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthService;
// 引入 AdminHealthSnapshotPort：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Method，用于本文件的类型声明与实现依赖。
import java.lang.reflect.Method;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;

// 覆盖Health的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminHealthControllerTests {

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 returnsOnlyStatusAndNonSensitiveModelConfiguration：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void returnsOnlyStatusAndNonSensitiveModelConfiguration() {
        // 取得当前表达式确定的业务值，保存为body供后续使用。
        var body = controller(port(
                // 传入管理端组件健康与失败任务快照对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminHealthSnapshot(
                        // 传入约定的文本或状态常量、Map经 of 处理得到的业务值、Map经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        "UP", Map.of("application", "UP"), Map.of(
                        // 传入约定的文本或状态常量、ModelSnapshot对象，按上方方法或记录构造器的参数顺序绑定。
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "chat-model", null),
                        // 传入约定的文本或状态常量、ModelSnapshot对象，按上方方法或记录构造器的参数顺序绑定。
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("CONFIGURED", "text-embedding-v4", 1024))),
                // 传入TaskSnapshot对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of())))
                // 调用健康端点并取得统一响应中的数据部分。
                .health().getBody().data();

        // 断言实际值等于预期 "UP"，核对当前场景的业务结果。
        assertThat(body.status()).isEqualTo("UP");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(body.components()).containsEntry("application",
                // 传入ComponentStatus对象，对应上方调用或结果构造中的参数。
                new com.example.smartmall.admin.api.AdminHealthResponse.ComponentStatus("UP"));
        // 断言实际值等于预期 "CONFIGURED"，核对当前场景的业务结果。
        assertThat(body.models().get("chat").status()).isEqualTo("CONFIGURED");
        // 断言实际值等于预期 "chat-model"，核对当前场景的业务结果。
        assertThat(body.models().get("chat").modelName()).isEqualTo("chat-model");
        // 断言实际值等于预期 1024，核对当前场景的业务结果。
        assertThat(body.models().get("embedding").dimensions()).isEqualTo(1024);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(body.toString()).doesNotContain("secret", "provider.invalid");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 reportsUnconfiguredModelsWithoutFailingHealthRead：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void reportsUnconfiguredModelsWithoutFailingHealthRead() {
        // 取得当前表达式确定的业务值，保存为body供后续使用。
        var body = controller(port(
                // 传入管理端组件健康与失败任务快照对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminHealthSnapshot(
                        // 传入约定的文本或状态常量、Map经 of 处理得到的业务值、Map经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        "DOWN", Map.of("application", "DOWN"), Map.of(
                        // 传入约定的文本或状态常量、ModelSnapshot对象，按上方方法或记录构造器的参数顺序绑定。
                        "chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null),
                        // 传入约定的文本或状态常量、ModelSnapshot对象，按上方方法或记录构造器的参数顺序绑定。
                        "embedding", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", "text-embedding-v4", null))),
                // 传入TaskSnapshot对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of())))
                // 调用健康端点并取得统一响应中的数据部分。
                .health().getBody().data();

        // 断言实际值等于预期 "DOWN"，核对当前场景的业务结果。
        assertThat(body.status()).isEqualTo("DOWN");
        // 断言实际值等于预期 "NOT_CONFIGURED"，核对当前场景的业务结果。
        assertThat(body.models().get("chat").status()).isEqualTo("NOT_CONFIGURED");
        // 断言实际值等于预期 "NOT_CONFIGURED"，核对当前场景的业务结果。
        assertThat(body.models().get("embedding").status()).isEqualTo("NOT_CONFIGURED");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 mapsQueueAndFailedTaskSnapshots：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void mapsQueueAndFailedTaskSnapshots() {
        // 取得按当前业务参数计算或拼接得到的值，保存为最近失败时间供后续使用。
        LocalDateTime failedAt = LocalDateTime.parse("2026-10-20T12:34:56");
        // 取得当前表达式确定的业务值，保存为body供后续使用。
        var body = controller(port(
                // 传入管理端组件健康与失败任务快照对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminHealthSnapshot("UP", Map.of("mysql", "UP"), Map.of()),
                // 传入TaskSnapshot对象，对应上方调用或结果构造中的参数。
                new AdminHealthSnapshotPort.AdminTaskSnapshot(
                        // 传入QueueSnapshot对象，对应上方调用或结果构造中的参数。
                        List.of(new AdminHealthSnapshotPort.QueueSnapshot("index-jobs", 4, 2),
                                // 传入QueueSnapshot对象，对应上方调用或结果构造中的参数。
                                new AdminHealthSnapshotPort.QueueSnapshot("outbox-events", 7, 1)),
                        // 传入FailedTaskSnapshot对象，对应上方调用或结果构造中的参数。
                        List.of(new AdminHealthSnapshotPort.FailedTaskSnapshot(
                                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、3、最近失败时间，按上方方法或记录构造器的参数顺序绑定。
                                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行超时。", 3, failedAt)))))
                // 调用健康端点并取得统一响应中的数据部分。
                .health().getBody().data();

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(body.queues()).containsExactly(
                // 传入QueueStatus对象，对应上方调用或结果构造中的参数。
                new AdminHealthResponse.QueueStatus("index-jobs", 4, 2),
                // 传入QueueStatus对象，对应上方调用或结果构造中的参数。
                new AdminHealthResponse.QueueStatus("outbox-events", 7, 1));
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(body.failedTasks()).containsExactly(new AdminHealthResponse.FailedTask(
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、3、最近失败时间，按上方方法或记录构造器的参数顺序绑定。
                "18446744073709551615", "KNOWLEDGE_INDEX", "42", "任务执行超时。", 3, failedAt));
        // 断言实际值等于预期 java.time.ZoneOffset.UTC，核对当前场景的业务结果。
        assertThat(body.checkedAt().getOffset()).isEqualTo(java.time.ZoneOffset.UTC);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 treatsMissingTaskSnapshotAsEmptyCollections：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void treatsMissingTaskSnapshotAsEmptyCollections() {
        // 创建健康快照查询端口的模拟对象，用于隔离依赖并控制测试输入。
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true);
        // 设定模拟依赖对读取Health快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                // 传入约定的文本或状态常量、Map经 of 处理得到的业务值、Map中的of，按上方方法或记录构造器的参数顺序绑定。
                "UP", Map.of("application", "UP"), Map.of()));
        // 设定模拟依赖对taskSnapshot的返回值，准备当前场景所需前提。
        when(port.taskSnapshot()).thenReturn(null);

        // 取得当前表达式确定的业务值，保存为body供后续使用。
        var body = controller(port).health().getBody().data();

        // 断言没有命中记录或结果集合为空。
        assertThat(body.queues()).isEmpty();
        // 断言没有命中记录或结果集合为空。
        assertThat(body.failedTasks()).isEmpty();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 requiresHealthReadAuthority：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void requiresHealthReadAuthority() throws NoSuchMethodException {
        // 取得class经 getDeclaredMethod 处理得到的业务值，保存为平台健康快照端口供后续使用。
        Method health = AdminHealthController.class.getDeclaredMethod("health");

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(health.getAnnotation(PreAuthorize.class).value())
                // 断言实际值等于预期 "hasAuthority('health:read')"，核对当前场景的业务结果。
                .isEqualTo("hasAuthority('health:read')");
    }

    // port。
    private static AdminHealthSnapshotPort port(AdminHealthSnapshotPort.AdminHealthSnapshot snapshot,
            // 接收任务队列与失败任务摘要，供本方法或记录组件使用。
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks) {
        // 创建健康快照查询端口的模拟对象，用于隔离依赖并控制测试输入。
        AdminHealthSnapshotPort port = mock(AdminHealthSnapshotPort.class);
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(port.mayRead(7)).thenReturn(true);
        // 设定模拟依赖对读取Health快照的返回值，准备当前场景所需前提。
        when(port.snapshot()).thenReturn(snapshot);
        // 设定模拟依赖对taskSnapshot的返回值，准备当前场景所需前提。
        when(port.taskSnapshot()).thenReturn(tasks);
        // 返回健康快照查询端口。
        return port;
    }

    // controller。
    private static AdminHealthController controller(AdminHealthSnapshotPort port) {
        // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
        CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of("health:read"))));
        // 构造并返回Health对象，字段按下方实参组织。
        return new AdminHealthController(new AdminHealthService(port, principals));
    }
}
