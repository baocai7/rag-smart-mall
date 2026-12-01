// 声明ModelBudget所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AdminModelBudgetController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminModelBudgetController;
// 引入 ModelBudgetSnapshotService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.ModelBudgetSnapshotService;
// 引入 ModelCallBudgetSnapshot：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 Method，用于本文件的类型声明与实现依赖。
import java.lang.reflect.Method;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;

// 覆盖ModelBudget的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminModelBudgetControllerTests {
    // 创建模型预算使用快照应用服务的模拟对象，用于隔离依赖并控制测试输入。
    private final ModelBudgetSnapshotService service = mock(ModelBudgetSnapshotService.class);
    // 取得ModelBudget对象，保存为controller供后续使用。
    private final AdminModelBudgetController controller = new AdminModelBudgetController(service);

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 mapsCountersAndResetBoundaryWithoutProviderConfiguration：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void mapsCountersAndResetBoundaryWithoutProviderConfiguration() {
        // 取得按当前业务参数计算或拼接得到的值，保存为resetsAt供后续使用。
        Instant resetsAt = Instant.parse("2026-10-21T00:00:00Z");
        // 设定模拟依赖对读取ModelBudget并组织返回快照的返回值，准备当前场景所需前提。
        when(service.read()).thenReturn(new ModelCallBudgetSnapshot(200, 13, 1000, 44, resetsAt));

        // 取得controller中的本次读取结果快照，保存为HTTP 响应供后续使用。
        var response = controller.snapshot();

        // 断言实际值等于预期 200，核对当前场景的业务结果。
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 断言实际值等于预期 200，核对当前场景的业务结果。
        assertThat(response.getBody().data().chatLimit()).isEqualTo(200);
        // 断言实际值等于预期 13，核对当前场景的业务结果。
        assertThat(response.getBody().data().chatUsed()).isEqualTo(13);
        // 断言实际值等于预期 44，核对当前场景的业务结果。
        assertThat(response.getBody().data().embeddingUsed()).isEqualTo(44);
        // 断言实际值等于预期 resetsAt，核对当前场景的业务结果。
        assertThat(response.getBody().data().resetsAt()).isEqualTo(resetsAt);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 controllerRequiresConfigManageAuthority：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void controllerRequiresConfigManageAuthority() throws Exception {
        // 取得class经 getAnnotation 处理得到的业务值，保存为classAnnotation供后续使用。
        PreAuthorize classAnnotation = AdminModelBudgetController.class.getAnnotation(PreAuthorize.class);
        // 断言实际值等于预期 "hasAuthority('config:manage')"，核对当前场景的业务结果。
        assertThat(classAnnotation.value()).isEqualTo("hasAuthority('config:manage')");
        // 取得class经 getDeclaredMethod 处理得到的业务值，保存为method供后续使用。
        Method method = AdminModelBudgetController.class.getDeclaredMethod("snapshot");
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
    }
}
