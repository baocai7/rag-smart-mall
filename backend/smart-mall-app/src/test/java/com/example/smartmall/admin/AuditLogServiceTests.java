// 声明审计日志所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 doNothing：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.doNothing;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AuditLogService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AuditLogService;
// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogQuery：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogQuery;
// 引入 AuditLogRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 FileObjectStorageService：文件对象存储模块提供的类型或工具。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 ByteArrayInputStream：读写导出流并处理 I/O 失败。
import java.io.ByteArrayInputStream;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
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

// 覆盖审计日志的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AuditLogServiceTests {
    // 创建审计日志数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    // 创建files的模拟对象，用于隔离依赖并控制测试输入。
    private final FileObjectStorageService files = mock(FileObjectStorageService.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得审计日志对象，保存为审计日志应用服务供后续使用。
    private final AuditLogService service = new AuditLogService(repository, new ObjectMapper(),
            // 传入TraceId对象，对应上方调用或结果构造中的参数。
            new TraceIdGenerator(), files, principals);

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 准备审计日志测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void setUp() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(true);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 returnsOpaqueCursorOnlyWhenAnotherPageExists：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void returnsOpaqueCursorOnlyWhenAnotherPageExists(){
        // 取得LocalDateTime经 of 处理得到的业务值，保存为当前 UTC 时间供后续使用。
        LocalDateTime now=LocalDateTime.of(2026,10,20,1,2,3,123_000_000);
        // 设定模拟依赖对find的返回值，准备当前场景所需前提。
        when(repository.find(any())).thenReturn(List.of(entry(3,now),entry(2,now.minusSeconds(1)),entry(1,now.minusSeconds(2))));
        // 取得读取审计日志列表的结果，保存为页码供后续使用。
        var page=service.list(null,null,null,null,null,null,null,null,null,"2");
        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat(page.items()).hasSize(2);
        // 断言当前业务条件成立。
        assertThat(page.hasMore()).isTrue();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(page.nextCursor()).isNotBlank();
        // 验证find已按预期执行。
        verify(repository).find(org.mockito.ArgumentMatchers.argThat(q -> q.limit()==3));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedCursorAndInvalidRangeBeforeQuery(){
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,null,null,"bad","10"))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,"2026-10-21T00:00:00","2026-10-20T00:00:00",null,null))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 recordsReasonAndExplicitConfirmationAsAnExportJob：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void recordsReasonAndExplicitConfirmationAsAnExportJob(){
        // 传入ArgumentMatchers经 anyLong 处理得到的业务值，对应上方调用或结果构造中的参数。
        doNothing().when(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString());
        // 取得校验导出理由、确认语及范围，写入待审核导出申请的结果，保存为接口请求数据供后续使用。
        var request=service.requestExport(7,Set.of("PLATFORM_ADMIN"),"Quarterly security review evidence collection",
                // 传入约定的文本或状态常量、空值、空值、空值、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                "EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(Long.parseUnsignedLong(request.requestId())).isPositive();
        // 断言实际值等于预期 "PENDING"，核对当前场景的业务结果。
        assertThat(request.status()).isEqualTo("PENDING");
        // 验证写入导出申请及其范围和确认凭据已按预期执行。
        verify(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.contains("Quarterly security"),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.matches("[a-f0-9]{64}"));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 rejectsShortExportReason：确认被禁止的依赖调用没有发生；验证约定的异常类型。
    void rejectsShortExportReason(){
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.requestExport(7,Set.of(),"too short","EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 requiresExactHighRiskConfirmation：确认被禁止的依赖调用没有发生；验证约定的异常类型。
    void requiresExactHighRiskConfirmation(){
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                // 传入约定的文本或状态常量、约定的文本或状态常量、空值、空值、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                "Quarterly security review evidence collection","EXPORT",null,null,null,null,null,null,null,null))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                // 传入约定的文本或状态常量、约定的文本或状态常量、空值、空值、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                "Quarterly security review evidence collection"," EXPORT AUDIT LOGS ",null,null,null,null,null,null,null,null))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                // 传入未认证错误，对应上方调用或结果构造中的参数。
                ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).find(any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeQuery() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                // 传入权限不足错误，对应上方调用或结果构造中的参数。
                ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).find(any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.find(any())).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回List经 of 处理得到的业务值。
            return List.of(entry(3, LocalDateTime.of(2026, 10, 20, 1, 2, 3)));
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                // 传入权限不足错误，对应上方调用或结果构造中的参数。
                ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void listReadThenIdentityChangeWithholdsPage() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.find(any())).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回空的不可变列表。
            return List.of();
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                // 传入权限不足错误，对应上方调用或结果构造中的参数。
                ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                // 传入依赖不可用错误，对应上方调用或结果构造中的参数。
                ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证find已按预期执行。
        verify(repository).find(any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedExportRequestIdBeforeQuery() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.exportRequest(null));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.exportRequest(" "));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.exportRequest("0"));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.exportRequest("bad"));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeExportRequestQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.exportRequest("996200"), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeExportRequestQuery() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.exportRequest("996200"), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void exportRequestReadThenCurrentGrantRevocationWithholdsDetail() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findExportRequest(996200L)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回当前表达式确定的业务值。
            return export(996200L);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.exportRequest("996200"), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingExportRequestReadThenRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findExportRequest(996299L)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回空值。
            return null;
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.exportRequest("996299"), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void exportRequestReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对按申请 ID 查询导出审批与执行状态的返回值，准备当前场景所需前提。
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.exportRequest("996200"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证按申请 ID 查询导出审批与执行状态已按预期执行。
        verify(repository).findExportRequest(996200L);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeExportAppend() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> request(), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).appendExportRequest(anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeExportAppend() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).appendExportRequest(anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void exportAppendThenCurrentGrantRevocationWithholdsRequest() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        // 向上方调用传入按当前业务参数计算或拼接得到的值。
        org.mockito.Mockito.doAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回空值。
            return null;
        // 向上方调用传入ArgumentMatchers经 eq 处理得到的业务值。
        }).when(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
        // 验证写入导出申请及其范围和确认凭据已按预期执行。
        verify(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void exportAppendThenIdentityChangeWithholdsRequest() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong())).thenReturn(true);
        // 向上方调用传入按当前业务参数计算或拼接得到的值。
        org.mockito.Mockito.doAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回空值。
            return null;
        // 向上方调用传入ArgumentMatchers经 eq 处理得到的业务值。
        }).when(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void exportAppendThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> request(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证写入导出申请及其范围和确认凭据已按预期执行。
        verify(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedDecisionIdAndShortReasonBeforeQuery() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.decideExport(null, 8, true, "Reviewed for incident investigation"));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.decideExport("bad", 8, true, "Reviewed for incident investigation"));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.decideExport("996200", 8, true, "no"));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeDecision() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> decide(), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeDecision() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对核实当前数据库授权是否允许审批或下载审计导出的返回值，准备当前场景所需前提。
        when(repository.mayExport(8)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> decide(), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void decideWriteThenCurrentGrantRevocationWithholdsResult() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对按申请 ID 查询导出审批与执行状态的返回值，准备当前场景所需前提。
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        // 设定模拟依赖对禁止申请人自审，并以条件更新写入审批决定和审计记录的返回值，准备当前场景所需前提。
        when(repository.decideExport(org.mockito.ArgumentMatchers.eq(996200L), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.eq(true),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回当前格式、状态、成员或数量检查的布尔判定。
                    return true;
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> decide(), ErrorCode.ACCESS_DENIED);
        // 验证禁止申请人自审，并以条件更新写入审批决定和审计记录已按预期执行。
        verify(repository).decideExport(org.mockito.ArgumentMatchers.eq(996200L), org.mockito.ArgumentMatchers.eq(7L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.eq(true),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingDecisionThenRevocationIsDeniedNotNotFound() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findExportRequest(996299L)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回空值。
            return null;
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.decideExport("996299", 8, true, "Reviewed for incident investigation"),
                // 传入权限不足错误，对应上方调用或结果构造中的参数。
                ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void decideWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对核实当前数据库授权是否允许审批或下载审计导出的返回值，准备当前场景所需前提。
        when(repository.mayExport(8)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对按申请 ID 查询导出审批与执行状态的返回值，准备当前场景所需前提。
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        // 设定模拟依赖对禁止申请人自审，并以条件更新写入审批决定和审计记录的返回值，准备当前场景所需前提。
        when(repository.decideExport(anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyBoolean(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> decide(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证禁止申请人自审，并以条件更新写入审批决定和审计记录已按预期执行。
        verify(repository).decideExport(anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyBoolean(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedDownloadIdBeforeQuery() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.downloadExport(null, 8));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.downloadExport("bad", 8));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(files);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeDownload() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> download(), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(files);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeDownload() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对核实当前数据库授权是否允许审批或下载审计导出的返回值，准备当前场景所需前提。
        when(repository.mayExport(8)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> download(), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(files);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void downloadMarkThenCurrentGrantRevocationWithholdsFile() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对读取尚未下载且未过期的导出文件信息的返回值，准备当前场景所需前提。
        when(repository.findExportDownload(996210L)).thenReturn(artifact());
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(files.get("audit-export/996210.csv")).thenReturn(new ByteArrayInputStream(new byte[] { 1 }));
        // 设定模拟依赖对原子消耗一次性下载资格并追加审计记录的返回值，准备当前场景所需前提。
        when(repository.markDownloaded(org.mockito.ArgumentMatchers.eq(996210L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回当前格式、状态、成员或数量检查的布尔判定。
                    return true;
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> download(), ErrorCode.ACCESS_DENIED);
        // 验证原子消耗一次性下载资格并追加审计记录已按预期执行。
        verify(repository).markDownloaded(org.mockito.ArgumentMatchers.eq(996210L),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingDownloadThenRevocationIsDeniedNotConflict() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findExportDownload(996299L)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回空值。
            return null;
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.downloadExport("996299", 8), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).markDownloaded(anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                org.mockito.ArgumentMatchers.any());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(files);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void downloadMarkThenAuthorizationDependencyFailureIsUnavailable() {
        // 设置具备导出审核权限的测试身份。
        reviewer();
        // 设定模拟依赖对核实当前数据库授权是否允许审批或下载审计导出的返回值，准备当前场景所需前提。
        when(repository.mayExport(8)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对读取尚未下载且未过期的导出文件信息的返回值，准备当前场景所需前提。
        when(repository.findExportDownload(996210L)).thenReturn(artifact());
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(files.get("audit-export/996210.csv")).thenReturn(new ByteArrayInputStream(new byte[] { 1 }));
        // 设定模拟依赖对原子消耗一次性下载资格并追加审计记录的返回值，准备当前场景所需前提。
        when(repository.markDownloaded(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> download(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证原子消耗一次性下载资格并追加审计记录已按预期执行。
        verify(repository).markDownloaded(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any());
    }

    // 执行被测操作，并断言抛出的 API 业务错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    // 断言非法输入返回参数校验失败。
    private void assertValidation(Runnable action) {
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(action, ErrorCode.VALIDATION_FAILED);
    }

    // 调用本用例的审计导出申请入口。
    private AuditLogService.ExportRequestResult request() {
        // 返回校验导出理由、确认语及范围，写入待审核导出申请的结果。
        return service.requestExport(7, Set.of("PLATFORM_ADMIN"),
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "Quarterly security review evidence collection", "EXPORT AUDIT LOGS",
                // 传入空值、空值、空值、空值、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                null, null, null, null, null, null, null, null);
    }

    // 设置具备导出审核权限的测试身份。
    private void reviewer() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
        // 设定模拟依赖对核实当前数据库授权是否允许审批或下载审计导出的返回值，准备当前场景所需前提。
        when(repository.mayExport(8)).thenReturn(true);
    }

    // 调用本用例的审计导出审批入口。
    private AuditLogService.ExportDecisionResult decide() {
        // 返回禁止申请人自审，并以条件更新写入审批决定和审计记录的结果。
        return service.decideExport("996200", 8, true, "Reviewed for incident investigation");
    }

    // 调用本用例的一次性导出下载入口。
    private AuditLogService.ExportDownload download() {
        // 返回取得可下载文件流，原子标记已下载，并在返回前复核导出权限的结果。
        return service.downloadExport("996210", 8);
    }

    // artifact。
    private AuditLogRepository.AuditExportDownload artifact() {
        // 构造并返回AuditExportDownload对象，字段按下方实参组织。
        return new AuditLogRepository.AuditExportDownload(996210L, "audit-export/996210.csv",
                // 传入约定的文本或状态常量、约定的文本或状态常量、12，按上方方法或记录构造器的参数顺序绑定。
                "text/csv", "export.csv", 12);
    }

    // 校验历史版本状态并生成历史条目。
    private AuditLogEntry entry(long id,LocalDateTime at){return new AuditLogEntry(id,"01ARZ3NDEKTSV4RRFFQ69G5FAV",7L,"PLATFORM_ADMIN","TEST_ACTION","TEST","1","SUCCESS",null,null,at);}

    // export。
    private com.example.smartmall.admin.domain.AuditExportRequest export(long id) {
        // 构造并返回审计导出申请对象，字段按下方实参组织。
        return new com.example.smartmall.admin.domain.AuditExportRequest(id, "AUD-EXP-" + id, "PENDING", 0,
                // 传入7L、空值、LocalDateTime经 of 处理得到的业务值、空值，按上方方法或记录构造器的参数顺序绑定。
                7L, null, LocalDateTime.of(2026, 10, 20, 12, 0), null);
    }
}
