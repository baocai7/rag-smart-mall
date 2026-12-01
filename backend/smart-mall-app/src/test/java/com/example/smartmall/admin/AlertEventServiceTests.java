// 声明平台告警事件所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyInt：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AlertEventService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AlertEventService;
// 引入 AlertEvent：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEvent;
// 引入 AlertEventRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEventRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖平台告警事件的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AlertEventServiceTests {
    // 创建平台告警事件数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    private final AlertEventRepository repository = mock(AlertEventRepository.class);
    // 取得平台告警事件对象，保存为平台告警事件应用服务供后续使用。
    private final AlertEventService service = new AlertEventService(repository, new TraceIdGenerator(),
            // 传入CurrentPrincipal对象，对应上方调用或结果构造中的参数。
            () -> Optional.of(new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("alert:manage"))));

    // 通过构造器接收平台告警事件所需依赖，并保存供后续业务调用。
    AlertEventServiceTests() {
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 normalizesAndBoundsAlertListFilters：验证约定的异常类型。
    void normalizesAndBoundsAlertListFilters() {
        // 设定模拟依赖对find的返回值，准备当前场景所需前提。
        when(repository.find("OPEN", "CRITICAL", "REDIS", 20)).thenReturn(List.of());
        // 断言没有命中记录或结果集合为空。
        assertThat(service.list(" open ", "critical", "redis", "20")).isEmpty();
        // 验证find已按预期执行。
        verify(repository).find("OPEN", "CRITICAL", "REDIS", 20);

        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.list("UNKNOWN", null, null, null))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.list(null, null, null, "101"))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidStatusIsRejectedBeforeAuthorization() {
        // 构造输入参数校验失败错误。
        invalid("UNKNOWN", null, null, null);
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidSeverityIsRejectedBeforeAuthorization() {
        // 构造输入参数校验失败错误。
        invalid(null, "LOUD", null, null);
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidComponentIsRejectedBeforeAuthorization() {
        // 构造输入参数校验失败错误。
        invalid(null, null, "CPU", null);
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void invalidLimitIsRejectedBeforeAuthorization() {
        // 构造输入参数校验失败错误。
        invalid(null, null, null, "0");
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void nonNumericLimitIsRejectedBeforeAuthorization() {
        // 构造输入参数校验失败错误。
        invalid(null, null, null, "ten");
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void listThenIdentityChangeWithholdsPage() {
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.find(null, null, null, 50)).thenAnswer(i -> {
            // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
            when(repository.findAuthorizedRole(7L)).thenReturn(null);
            // 返回空的不可变列表。
            return List.of();
        });
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.list(null, null, null, null)).isInstanceOfSatisfying(ApiException.class,
                // 断言实际值等于预期 ErrorCode.ACCESS_DENIED)，核对当前场景的业务结果。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingAlertThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findById(19L)).thenAnswer(i -> {
            // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
            when(repository.findAuthorizedRole(7L)).thenReturn(null);
            // 返回空值。
            return null;
        });
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.acknowledge(19L)).isInstanceOfSatisfying(ApiException.class,
                // 断言实际值等于预期 ErrorCode.ACCESS_DENIED)，核对当前场景的业务结果。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).acknowledge(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
    }
    // 构造输入参数校验失败错误。
    private void invalid(String status, String severity, String component, String limit) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.list(status, severity, component, limit)).isInstanceOfSatisfying(ApiException.class,
                // 断言实际值等于预期 ErrorCode.VALIDATION_FAILED)，核对当前场景的业务结果。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findAuthorizedRole(org.mockito.ArgumentMatchers.anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).find(any(), any(), any(), anyInt());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 acknowledgesOnlyOpenAlertsAndAuditsTheTransition：验证约定的异常类型。
    void acknowledgesOnlyOpenAlertsAndAuditsTheTransition() {
        // 取得当前表达式确定的业务值，保存为open供后续使用。
        AlertEvent open = event("OPEN");
        // 取得当前表达式确定的业务值，保存为acknowledged供后续使用。
        AlertEvent acknowledged = event("ACKNOWLEDGED");
        // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
        when(repository.findById(19L)).thenReturn(open, acknowledged);
        // 设定模拟依赖对把仍处于 OPEN 的告警确认为已知，并写入操作者审计的返回值，准备当前场景所需前提。
        when(repository.acknowledge(19L, 7L)).thenReturn(true);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(service.acknowledge(19L).status())
                // 断言实际值等于预期 "ACKNOWLEDGED"，核对当前场景的业务结果。
                .isEqualTo("ACKNOWLEDGED");
        // 验证追加audit已按预期执行。
        verify(repository).appendAudit(org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq("ALERT_ACKNOWLEDGED"), org.mockito.ArgumentMatchers.eq(19L));

        // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
        when(repository.findById(20L)).thenReturn(event("CLOSED"));
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.acknowledge(20L))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 onlyAcknowledgedAlertsCanBeClosed：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void onlyAcknowledgedAlertsCanBeClosed() {
        // 取得当前表达式确定的业务值，保存为acknowledged供后续使用。
        AlertEvent acknowledged = event("ACKNOWLEDGED");
        // 取得当前表达式确定的业务值，保存为closed供后续使用。
        AlertEvent closed = event("CLOSED");
        // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
        when(repository.findById(19L)).thenReturn(acknowledged, closed);
        // 设定模拟依赖对将已确认的告警关闭，并记录审计信息的返回值，准备当前场景所需前提。
        when(repository.close(19L)).thenReturn(true);

        // 断言实际值等于预期 "CLOSED"，核对当前场景的业务结果。
        assertThat(service.close(19L).status()).isEqualTo("CLOSED");
        // 验证追加audit已按预期执行。
        verify(repository).appendAudit(org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq("ALERT_CLOSED"), org.mockito.ArgumentMatchers.eq(19L));
    }

    // event。
    private AlertEvent event(String status) {
        // 构造并返回平台告警事件对象，字段按下方实参组织。
        return new AlertEvent(19L, "MODEL_LATENCY", "CRITICAL", "MODEL_API", status,
                // 传入空值、空值、空值、约定的文本或状态常量、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                null, null, null, "Latency threshold exceeded", null, null, null, LocalDateTime.now());
    }
}
