// 声明Audit所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 AdminAuditController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminAuditController;
// 引入 AuditLogService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AuditLogService;
// 引入 AuditExportRequest：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditExportRequest;
// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogPage：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogPage;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Method，用于本文件的类型声明与实现依赖。
import java.lang.reflect.Method;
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
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 HttpStatus：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpStatus;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;

// 覆盖Audit的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminAuditControllerTests {
    // 创建审计日志应用服务的模拟对象，用于隔离依赖并控制测试输入。
    private final AuditLogService service = mock(AuditLogService.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得Audit对象，保存为controller供后续使用。
    private final AdminAuditController controller = new AdminAuditController(service, principals);

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 mapsListFiltersEntriesAndUnsignedIdentifiers：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void mapsListFiltersEntriesAndUnsignedIdentifiers() {
        // 取得AuditLogEntry对象，保存为当前键值项或配置历史条目供后续使用。
        var entry = new AuditLogEntry(Long.MIN_VALUE, "trace-1", Long.MIN_VALUE,
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "PLATFORM_ADMIN", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS",
                // 传入约定的文本或状态常量、约定的文本或状态常量、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                "{\"before\":1}", "{\"after\":2}", LocalDateTime.parse("2026-10-20T12:34:56"));
        // 设定模拟依赖对读取Audit列表的返回值，准备当前场景所需前提。
        when(service.list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25"))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(new AuditLogPage(List.of(entry), true, "next"));

        // 取得按当前业务参数计算或拼接得到的值，保存为HTTP 响应供后续使用。
        var response = controller.list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25");

        // 断言实际值等于预期 HttpStatus.OK，核对当前场景的业务结果。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        // 断言所需结果或字段已生成。
        assertThat(response.getBody()).isNotNull();
        // 取得HTTP 响应经 getBody 处理得到的业务值，保存为页码供后续使用。
        var page = response.getBody().data();
        // 断言当前业务条件成立。
        assertThat(page.hasMore()).isTrue();
        // 断言实际值等于预期 "next"，核对当前场景的业务结果。
        assertThat(page.nextCursor()).isEqualTo("next");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(page.items()).containsExactly(new AdminAuditController.AuditEntryResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、约定的文本或状态常量、ID 的无符号十进制文本，避免前端数字精度丢失，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(Long.MIN_VALUE), "trace-1", Long.toUnsignedString(Long.MIN_VALUE),
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "PLATFORM_ADMIN", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS",
                // 传入约定的文本或状态常量、约定的文本或状态常量、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                "{\"before\":1}", "{\"after\":2}", LocalDateTime.parse("2026-10-20T12:34:56")));
        // 验证读取Audit列表已按预期执行。
        verify(service).list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 requestExportUsesCurrentPrincipalAndReturnsAccepted：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void requestExportUsesCurrentPrincipalAndReturnsAccepted() {
        // 取得CurrentPrincipal对象，保存为当前认证主体供后续使用。
        var principal = new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("audit:read"));
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(principal));
        // 取得ExportRequest对象，保存为本次处理结果供后续使用。
        var result = new AuditLogService.ExportRequestResult("18446744073709551614", "PENDING");
        // 设定模拟依赖对校验导出理由、确认语及范围，写入待审核导出申请的返回值，准备当前场景所需前提。
        when(service.requestExport(7L, Set.of("PLATFORM_ADMIN"), "Quarterly security review evidence collection",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "EXPORT AUDIT LOGS", "7", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59")).thenReturn(result);

        // 取得controller经 requestExport 处理得到的业务值，保存为HTTP 响应供后续使用。
        var response = controller.requestExport(
                // 传入Export对象，对应上方调用或结果构造中的参数。
                new AdminAuditController.ExportRequest("Quarterly security review evidence collection",
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "EXPORT AUDIT LOGS"),
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "7", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59");

        // 断言实际值等于预期 HttpStatus.ACCEPTED，核对当前场景的业务结果。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        // 断言所需结果或字段已生成。
        assertThat(response.getBody()).isNotNull();
        // 断言实际值等于预期 result，核对当前场景的业务结果。
        assertThat(response.getBody().data()).isEqualTo(result);
        // 验证校验导出理由、确认语及范围，写入待审核导出申请已按预期执行。
        verify(service).requestExport(7L, Set.of("PLATFORM_ADMIN"),
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "Quarterly security review evidence collection", "EXPORT AUDIT LOGS", "7",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "2026-10-20T00:00:00", "2026-10-20T23:59:59");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 mapsExportRequestAndUnsignedRelatedIdentifiers：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void mapsExportRequestAndUnsignedRelatedIdentifiers() {
        // 取得审计导出申请对象，保存为接口请求数据供后续使用。
        var request = new AuditExportRequest(Long.MIN_VALUE, "JOB-1", "READY", 100,
                // 传入当前表达式确定的业务值、当前表达式确定的业务值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                Long.MIN_VALUE, Long.MIN_VALUE, LocalDateTime.parse("2026-10-20T12:34:56"),
                // 传入按当前业务参数计算或拼接得到的值，对应上方调用或结果构造中的参数。
                LocalDateTime.parse("2026-10-20T12:35:56"));
        // 设定模拟依赖对读取导出申请状态并在返回前复核实时权限的返回值，准备当前场景所需前提。
        when(service.exportRequest("18446744073709551615")).thenReturn(request);

        // 取得controller经 exportRequest 处理得到的业务值，保存为HTTP 响应供后续使用。
        var response = controller.exportRequest("18446744073709551615");

        // 断言所需结果或字段已生成。
        assertThat(response.getBody()).isNotNull();
        // 断言实际值等于预期 new AdminAuditController.ExportRequestResponse(，核对当前场景的业务结果。
        assertThat(response.getBody().data()).isEqualTo(new AdminAuditController.ExportRequestResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、约定的文本或状态常量、约定的文本或状态常量、100，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(Long.MIN_VALUE), "JOB-1", "READY", 100,
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、ID 的无符号十进制文本，避免前端数字精度丢失，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(Long.MIN_VALUE), Long.toUnsignedString(Long.MIN_VALUE),
                // 传入按当前业务参数计算或拼接得到的值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                LocalDateTime.parse("2026-10-20T12:34:56"), LocalDateTime.parse("2026-10-20T12:35:56")));
        // 验证读取导出申请状态并在返回前复核实时权限已按预期执行。
        verify(service).exportRequest("18446744073709551615");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 decisionUsesCurrentReviewerAndPassesApprovalChoice：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void decisionUsesCurrentReviewerAndPassesApprovalChoice() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(
                // 传入CurrentPrincipal对象，对应上方调用或结果构造中的参数。
                new CurrentPrincipal(9L, Set.of("PLATFORM_ADMIN"), Set.of("audit:export"))));
        // 取得ExportDecision对象，保存为本次处理结果供后续使用。
        var result = new AuditLogService.ExportDecisionResult("15", "APPROVED");
        // 设定模拟依赖对禁止申请人自审，并以条件更新写入审批决定和审计记录的返回值，准备当前场景所需前提。
        when(service.decideExport("15", 9L, true, "Reviewed for incident investigation"))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(result);

        // 取得controller经 decideExport 处理得到的业务值，保存为HTTP 响应供后续使用。
        var response = controller.decideExport("15",
                // 传入ExportDecision对象，对应上方调用或结果构造中的参数。
                new AdminAuditController.ExportDecision(true, "Reviewed for incident investigation"));

        // 断言所需结果或字段已生成。
        assertThat(response.getBody()).isNotNull();
        // 断言实际值等于预期 result，核对当前场景的业务结果。
        assertThat(response.getBody().data()).isEqualTo(result);
        // 验证禁止申请人自审，并以条件更新写入审批决定和审计记录已按预期执行。
        verify(service).decideExport("15", 9L, true, "Reviewed for incident investigation");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 downloadUsesCurrentActorAndReturnsSafeAttachmentHeaders：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void downloadUsesCurrentActorAndReturnsSafeAttachmentHeaders() throws java.io.IOException {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(
                // 传入CurrentPrincipal对象，对应上方调用或结果构造中的参数。
                new CurrentPrincipal(9L, Set.of("PLATFORM_ADMIN"), Set.of("audit:export"))));
        // 取得ByteArrayInputStream对象，保存为导出文件输入流供后续使用。
        var stream = new ByteArrayInputStream("csv".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 设定模拟依赖对取得可下载文件流，原子标记已下载，并在返回前复核导出权限的返回值，准备当前场景所需前提。
        when(service.downloadExport("15", 9L))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(new AuditLogService.ExportDownload(stream, "text/csv", "audit\"logs.csv", 3));

        // 取得controller经 downloadExport 处理得到的业务值，保存为HTTP 响应供后续使用。
        var response = controller.downloadExport("15");

        // 断言实际值等于预期 HttpStatus.OK，核对当前场景的业务结果。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        // 断言实际值等于预期 "text/csv"，核对当前场景的业务结果。
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("text/csv");
        // 断言实际值等于预期 3，核对当前场景的业务结果。
        assertThat(response.getHeaders().getContentLength()).isEqualTo(3);
        // 断言实际值等于预期 "no-store"，核对当前场景的业务结果。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(response.getHeaders().getFirst("Content-Disposition"))
                // 断言实际值等于预期 "attachment; filename=\"auditlogs.csv\""，核对当前场景的业务结果。
                .isEqualTo("attachment; filename=\"auditlogs.csv\"");
        // 断言所需结果或字段已生成。
        assertThat(response.getBody()).isNotNull();
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(response.getBody().getInputStream()).isSameAs(stream);
        // 验证取得可下载文件流，原子标记已下载，并在返回前复核导出权限已按预期执行。
        verify(service).downloadExport("15", 9L);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 protectsReadAndExportOperationsWithExpectedAuthorities：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void protectsReadAndExportOperationsWithExpectedAuthorities() throws NoSuchMethodException {
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(preAuthorize("list", String.class, String.class, String.class, String.class,
                // 传入当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                String.class, String.class, String.class, String.class, String.class, String.class).value())
                // 断言实际值等于预期 "hasAuthority('audit:read')"，核对当前场景的业务结果。
                .isEqualTo("hasAuthority('audit:read')");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(preAuthorize("requestExport", AdminAuditController.ExportRequest.class,
                // 传入当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                String.class, String.class, String.class, String.class, String.class, String.class,
                // 传入当前表达式确定的业务值、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                String.class, String.class).value()).isEqualTo("hasAuthority('audit:read')");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(preAuthorize("exportRequest", String.class).value())
                // 断言实际值等于预期 "hasAuthority('audit:read')"，核对当前场景的业务结果。
                .isEqualTo("hasAuthority('audit:read')");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(preAuthorize("decideExport", String.class, AdminAuditController.ExportDecision.class)
                // 向上方调用传入当前表达式确定的业务值。
                .value()).isEqualTo("hasAuthority('audit:export')");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(preAuthorize("downloadExport", String.class).value())
                // 断言实际值等于预期 "hasAuthority('audit:export')"，核对当前场景的业务结果。
                .isEqualTo("hasAuthority('audit:export')");
    }

    // preAuthorize。
    private PreAuthorize preAuthorize(String methodName, Class<?>... parameterTypes)
            // 声明底层数据库或密码学操作可能抛出的受检异常，交由调用方捕获处理。
            throws NoSuchMethodException {
        // 取得class经 getDeclaredMethod 处理得到的业务值，保存为method供后续使用。
        Method method = AdminAuditController.class.getDeclaredMethod(methodName, parameterTypes);
        // 返回method经 getAnnotation 处理得到的业务值。
        return method.getAnnotation(PreAuthorize.class);
    }
}
