// 声明DashboardPlatformTasks所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 DashboardTasksService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardTasksService;
// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：处理业务时间、时区及有效期。
import java.time.*;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 BeforeEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessResourceFailureException;

// 覆盖DashboardPlatformTasks的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DashboardPlatformTasksServiceTests {
    // 创建工作台待办任务数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得工作台待办任务对象，保存为工作台待办任务应用服务供后续使用。
    final DashboardTasksService service=new DashboardTasksService(repository,Clock.systemUTC(),principals);
    // 取得DashboardTaskQuery对象，保存为已校验的查询条件供后续使用。
    final DashboardTaskQuery query=new DashboardTaskQuery(DashboardMetric.PLATFORM_ALERTS,1,10);
    // 取得CurrentPrincipal对象，保存为admin供后续使用。
    final CurrentPrincipal admin=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("health:read","alert:manage"));
    // row。
    DashboardTaskRepository.Row row(String status,String error) { return new DashboardTaskRepository.Row("9","9","PLATFORM_ALERT",status,LocalDateTime.of(2026,10,25,0,0),error); }
    // 构造当前业务权限不足的 API 异常。
    void denied(CurrentPrincipal actor) { assertThatThrownBy(()->service.read(actor,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED)); }
    // currentGrant。
    @BeforeEach void currentGrant() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(admin));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
    }
    // 验证工作角色和该业务完整权限必须同时满足，高权限角色不能隐式代替其他工作角色。
    @Test void platformWorkRoleIsRequiredEvenWithBothPermissions() {
        // 逐项处理CurrentPrincipal对象，使每条记录遵循相同业务规则。
        for(String role:List.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","CUSTOMER")) denied(new CurrentPrincipal(7,Set.of(role),admin.permissions()));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void countPermissionAloneCannotBypassExistingAlertReadPermission() {
        // 构造当前业务权限不足的 API 异常。
        denied(new CurrentPrincipal(7,admin.roles(),Set.of("health:read")));
        // 构造当前业务权限不足的 API 异常。
        denied(new CurrentPrincipal(7,admin.roles(),Set.of("alert:manage")));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void openAndAcknowledgedAlertsExposeOnlyTheFixedProjection() {
        // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(2,List.of(row("OPEN",null),row("ACKNOWLEDGED",null))));
        // 取得读取DashboardPlatformTasks并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read(admin,query);assertThat(result.total()).isEqualTo(2);assertThat(result.items()).allSatisfy(i->{assertThat(i.route()).isEqualTo("/governance/health");assertThat(i.errorCode()).isNull();});
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 回归场景 explicitCombinedWorkRolesRetainThePlatformSlice：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    @Test void explicitCombinedWorkRolesRetainThePlatformSlice() {
        // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(0,List.of()));
        // 取得CurrentPrincipal对象，保存为本次处理结果供后续使用。
        var result=service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN","PRODUCT_OPERATOR"),admin.permissions()),query);
        // 断言实际值等于预期 "PLATFORM_ALERTS"，核对当前场景的业务结果。
        assertThat(result.metric()).isEqualTo("PLATFORM_ALERTS");assertThat(result.items()).isEmpty();
    }
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void closedUnknownOrUnsafeAlertProjectionsFailClosed() {
        // 取得Row对象，保存为changedResource供后续使用。
        var changedResource=new DashboardTaskRepository.Row("9","8","PLATFORM_ALERT","OPEN",LocalDateTime.now(),null);
        // 逐项处理List经 of 处理得到的业务值，使每条记录遵循相同业务规则。
        for(var invalid:List.of(row("CLOSED",null),row("unexpected",null),row("OPEN","INDEX_JOB_FAILED"),changedResource)) {
            // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
            assertThatThrownBy(()->service.read(admin,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void dependencyFailureDoesNotBecomeAZeroAlertTotal() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.findPage(query)).thenThrow(new DataAccessResourceFailureException("synthetic-private-error"));
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(admin,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
}
