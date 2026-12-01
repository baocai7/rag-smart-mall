// 声明平台告警所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyInt：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 anyString：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 doThrow：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.doThrow;
// 引入 inOrder：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.inOrder;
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
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 DataAccessResourceFailureException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 DataIntegrityViolationException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataIntegrityViolationException;

// 覆盖平台告警的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AlertAuthorityServiceTests {
    // 创建平台告警事件数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    private final AlertEventRepository repository = mock(AlertEventRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得平台告警事件对象，保存为平台告警事件应用服务供后续使用。
    private final AlertEventService service = new AlertEventService(repository, new TraceIdGenerator(), principals);

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"list", "acknowledge", "close"})
    // missingPrincipalCannotReadOrMutateAlerts。
    void missingPrincipalCannotReadOrMutateAlerts(String operation) {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError(operation, ErrorCode.UNAUTHORIZED);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"list", "acknowledge", "close"})
    // staleCachedPermissionDoesNotAuthorizeDatabaseDeniedActor。
    void staleCachedPermissionDoesNotAuthorizeDatabaseDeniedActor(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn(null);

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError(operation, ErrorCode.ACCESS_DENIED);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).find(any(), any(), any(), anyInt());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findById(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).acknowledge(anyLong(), anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).close(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void listDoesNotReleaseResultsAfterCurrentPermissionIsRevoked() {
        // 准备有效的当前测试身份。
        principal();
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", null);
        // 设定模拟依赖对find的返回值，准备当前场景所需前提。
        when(repository.find(null, null, null, 50)).thenReturn(java.util.List.of(event("OPEN")));

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError("list", ErrorCode.ACCESS_DENIED);

        // 取得当前表达式确定的业务值，保存为order供后续使用。
        var order = inOrder(repository);
        // 验证查询authorizedRole已按预期执行。
        order.verify(repository).findAuthorizedRole(7L);
        // 验证find已按预期执行。
        order.verify(repository).find(null, null, null, 50);
        // 验证查询authorizedRole已按预期执行。
        order.verify(repository).findAuthorizedRole(7L);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"acknowledge", "close"})
    // finalPermissionRevocationRejectsMutationsBeforeSuccessAudit。
    void finalPermissionRevocationRejectsMutationsBeforeSuccessAudit(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 准备告警状态迁移需要的当前记录与更新结果。
        prepareTransition(operation);
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", null);

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError(operation, ErrorCode.ACCESS_DENIED);

        // 取得当前表达式确定的业务值，保存为order供后续使用。
        var order = inOrder(repository);
        // 验证查询authorizedRole已按预期执行。
        order.verify(repository).findAuthorizedRole(7L);
        // 验证查询byId已按预期执行。
        order.verify(repository).findById(19L);
        // 若测试当前选择的业务操作经 equals 处理得到的业务值，进入此分支处理。
        if (operation.equals("acknowledge")) order.verify(repository).acknowledge(19L, 7L);
        // 前一条件未满足时验证或执行此处对应的另一条操作路径。
        else order.verify(repository).close(19L);
        // 验证查询authorizedRole已按预期执行。
        order.verify(repository).findAuthorizedRole(7L);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
        // Actual transaction rollback is verified separately by a database-backed test.
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"list", "acknowledge", "close"})
    // unavailableInitialAuthorizationFailsClosedWithoutBusinessAccess。
    void unavailableInitialAuthorizationFailsClosedWithoutBusinessAccess(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.findAuthorizedRole(7L)).thenThrow(new DataAccessResourceFailureException("private SQL detail"));

        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> invoke(operation)).isInstanceOfSatisfying(ApiException.class, error -> {
            // 断言实际值等于预期 ErrorCode.DEPENDENCY_UNAVAILABLE，核对当前场景的业务结果。
            org.assertj.core.api.Assertions.assertThat(error.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
            org.assertj.core.api.Assertions.assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findById(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).find(any(), any(), any(), anyInt());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).acknowledge(anyLong(), anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).close(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"list", "acknowledge", "close"})
    // unavailableFinalAuthorizationDoesNotReturnSuccessOrAudit。
    void unavailableFinalAuthorizationDoesNotReturnSuccessOrAudit(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 准备告警状态迁移需要的当前记录与更新结果。
        prepareTransition(operation);
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN")
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private SQL detail"));

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError(operation, ErrorCode.DEPENDENCY_UNAVAILABLE);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"acknowledge", "close"})
    // auditUsesFinalActuallyAuthorizedRoleInsteadOfCachedRoleOrdering。
    void auditUsesFinalActuallyAuthorizedRoleInsteadOfCachedRoleOrdering(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 准备告警状态迁移需要的当前记录与更新结果。
        prepareTransition(operation);
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", "ALERT_OPERATOR");

        // 按测试参数选择要执行的告警业务操作。
        invoke(operation);

        // 验证追加audit已按预期执行。
        verify(repository).appendAudit(eq(7L), eq("ALERT_OPERATOR"), anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                eq(operation.equals("acknowledge") ? "ALERT_ACKNOWLEDGED" : "ALERT_CLOSED"), eq(19L));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 auditWriteFailureKeepsItsExistingFailureType：验证约定的异常类型。
    void auditWriteFailureKeepsItsExistingFailureType() {
        // 准备有效的当前测试身份。
        principal();
        // 准备告警状态迁移需要的当前记录与更新结果。
        prepareTransition("acknowledge");
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
        // 取得DataIntegrityViolationException 异常对象，保存为failure供后续使用。
        var failure = new DataIntegrityViolationException("synthetic audit rejection");
        // 设定模拟依赖对when的返回值，准备当前场景所需前提。
        doThrow(failure).when(repository).appendAudit(eq(7L), eq("PLATFORM_ADMIN"), anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                eq("ALERT_ACKNOWLEDGED"), eq(19L));

        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> service.acknowledge(19L)).isSameAs(failure);
    }

    // 将下方场景注册为自动化测试。
    @ParameterizedTest
    // 从外部配置读取此依赖参数，并采用声明的默认值。
    @ValueSource(strings = {"acknowledge", "close"})
    // conditionalTransitionConflictDoesNotAppendAudit。
    void conditionalTransitionConflictDoesNotAppendAudit(String operation) {
        // 准备有效的当前测试身份。
        principal();
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
        // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
        when(repository.findById(19L)).thenReturn(event(operation.equals("acknowledge") ? "OPEN" : "ACKNOWLEDGED"));

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError(operation, ErrorCode.STATE_CONFLICT);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    void missingAlertRemainsNotFoundForAuthorizedActor() {
        // 准备有效的当前测试身份。
        principal();
        // 设定模拟依赖对查询authorizedRole的返回值，准备当前场景所需前提。
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");

        // 执行指定业务操作，并断言约定的异常错误码。
        assertError("acknowledge", ErrorCode.RESOURCE_NOT_FOUND);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoAudit();
    }

    // 准备有效的当前测试身份。
    private void principal() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7L,
                // 传入Set经 of 处理得到的业务值、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                Set.of("CUSTOMER", "PLATFORM_ADMIN"), Set.of("alert:manage"))));
    }

    // 准备告警状态迁移需要的当前记录与更新结果。
    private void prepareTransition(String operation) {
        // 若测试当前选择的业务操作经 equals 处理得到的业务值，进入此分支处理。
        if (operation.equals("acknowledge")) {
            // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
            when(repository.findById(19L)).thenReturn(event("OPEN"), event("ACKNOWLEDGED"));
            // 设定模拟依赖对把仍处于 OPEN 的告警确认为已知，并写入操作者审计的返回值，准备当前场景所需前提。
            when(repository.acknowledge(19L, 7L)).thenReturn(true);
        // 前一条件未满足时采用另一条业务处理路径。
        } else if (operation.equals("close")) {
            // 设定模拟依赖对查询byId的返回值，准备当前场景所需前提。
            when(repository.findById(19L)).thenReturn(event("ACKNOWLEDGED"), event("CLOSED"));
            // 设定模拟依赖对将已确认的告警关闭，并记录审计信息的返回值，准备当前场景所需前提。
            when(repository.close(19L)).thenReturn(true);
        }
    }

    // 执行指定业务操作，并断言约定的异常错误码。
    private void assertError(String operation, ErrorCode expected) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> invoke(operation)).isInstanceOfSatisfying(ApiException.class,
                // 断言实际值等于预期 expected)，核对当前场景的业务结果。
                error -> org.assertj.core.api.Assertions.assertThat(error.errorCode()).isEqualTo(expected));
    }

    // 按测试参数选择要执行的告警业务操作。
    private void invoke(String operation) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        switch (operation) {
            // 为 case "list" 返回此分支定义的权限、路由、状态或有效性判定。
            case "list" -> service.list(null, null, null, null);
            // 为 case "acknowledge" 返回此分支定义的权限、路由、状态或有效性判定。
            case "acknowledge" -> service.acknowledge(19L);
            // 为 case "close" 返回此分支定义的权限、路由、状态或有效性判定。
            case "close" -> service.close(19L);
            // 为 default 返回此分支定义的权限、路由、状态或有效性判定。
            default -> throw new IllegalArgumentException(operation);
        }
    }

    // verifyNoAudit。
    private void verifyNoAudit() {
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).appendAudit(anyLong(), any(), any(), any(), anyLong());
    }

    // event。
    private AlertEvent event(String status) {
        // 构造并返回平台告警事件对象，字段按下方实参组织。
        return new AlertEvent(19L, "MODEL_LATENCY", "CRITICAL", "MODEL_API", status,
                // 传入空值、空值、空值、约定的文本或状态常量、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                null, null, null, "Latency threshold exceeded", null, null, null,
                // 传入LocalDateTime经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
                LocalDateTime.of(2026, 10, 28, 19, 0));
    }
}
