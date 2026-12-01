// 声明审计导出后台任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 doAnswer：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.doAnswer;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;
// 引入 inOrder：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.inOrder;

// 引入 AuditExportWorkerService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AuditExportWorkerService;
// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 FileObjectStorageService：文件对象存储模块提供的类型或工具。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Files：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.file.Files;
// 引入 Path：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.file.Path;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 AtomicReference：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicReference;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 InOrder：提供模拟依赖、行为配置及调用验证。
import org.mockito.InOrder;

// 覆盖审计导出后台任务的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AuditExportWorkerServiceTests {

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 failedArtifactIsRetriedWithoutDeletingMetadataWhenStorageFails：确认被禁止的依赖调用没有发生；验证关键调用顺序。
    void failedArtifactIsRetriedWithoutDeletingMetadataWhenStorageFails() {
        // 创建审计日志数据仓储的模拟对象，用于隔离依赖并控制测试输入。
        AuditLogRepository repository = mock(AuditLogRepository.class);
        // 创建文件对象存储服务的模拟对象，用于隔离依赖并控制测试输入。
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        // 设定模拟依赖对bucket的返回值，准备当前场景所需前提。
        when(storage.bucket()).thenReturn("audit-bucket");
        // 设定模拟依赖对查找当前桶中失败导出任务遗留的文件对象的返回值，准备当前场景所需前提。
        when(repository.findFailedExportArtifacts("audit-bucket", 50)).thenReturn(List.of(
                // 传入FailedExportArtifact对象，对应上方调用或结果构造中的参数。
                new AuditLogRepository.FailedExportArtifact(77L, 100L, "audit-export/77.csv")));
        // 传入IllegalStateException 异常对象，对应上方调用或结果构造中的参数。
        org.mockito.Mockito.doThrow(new IllegalStateException("synthetic storage unavailable")).doNothing()
                // 将前面配置的返回值、故障或回调绑定到此模拟对象调用。
                .when(storage).delete("audit-export/77.csv");
        // 取得审计导出后台任务对象，保存为被测审计导出后台任务供后续使用。
        AuditExportWorkerService worker = new AuditExportWorkerService(repository, storage, new ObjectMapper());
        // 传入被测审计导出后台任务中的cleanupFailedArtifacts，对应上方调用或结果构造中的参数。
        worker.cleanupFailedArtifacts();
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).markFailedExportArtifactDeleted(77L, 100L, "audit-bucket");
        // 传入被测审计导出后台任务中的cleanupFailedArtifacts，对应上方调用或结果构造中的参数。
        worker.cleanupFailedArtifacts();
        // 取得当前表达式确定的业务值，保存为order供后续使用。
        InOrder order = inOrder(storage, repository);
        // 验证把运行时间超过配置上限的任务标记失败已按预期执行。
        order.verify(repository).failStaleExports(900, 50);
        // 验证删除审计导出后台任务记录已按预期执行。
        order.verify(storage).delete("audit-export/77.csv");
        // 验证把运行时间超过配置上限的任务标记失败已按预期执行。
        order.verify(repository).failStaleExports(900, 50);
        // 验证删除审计导出后台任务记录已按预期执行。
        order.verify(storage).delete("audit-export/77.csv");
        // 验证确认文件对象删除后标记元数据已清理已按预期执行。
        order.verify(repository).markFailedExportArtifactDeleted(77L, 100L, "audit-bucket");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 executionDeadlineMustBePositive：验证约定的异常类型。
    void executionDeadlineMustBePositive() {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new AuditExportWorkerService(
                // 传入当前表达式确定的业务值、当前表达式确定的业务值、Object对象、零，按上方方法或记录构造器的参数顺序绑定。
                mock(AuditLogRepository.class), mock(FileObjectStorageService.class), new ObjectMapper(), 0))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(IllegalArgumentException.class);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证导出 CSV 对单元格正确转义，并阻止电子表格公式注入。
    void writesFormulaSafeCsvAndRemovesArtifactWhenCompletionLosesRace() throws Exception {
        // 创建审计日志数据仓储的模拟对象，用于隔离依赖并控制测试输入。
        AuditLogRepository repository = mock(AuditLogRepository.class);
        // 创建文件对象存储服务的模拟对象，用于隔离依赖并控制测试输入。
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        // 取得AuditExportJob对象，保存为已领取的导出任务供后续使用。
        AuditLogRepository.AuditExportJob job = new AuditLogRepository.AuditExportJob(
                // 传入77L、约定的文本或状态常量、9L，按上方方法或记录构造器的参数顺序绑定。
                77L, "{\"filters\":{}}", 9L);
        // 设定模拟依赖对原子领取一条已批准且可执行的导出任务的返回值，准备当前场景所需前提。
        when(repository.claimApprovedExport(any())).thenReturn(job);
        // 设定模拟依赖对按已审批的筛选范围读取待导出审计日志的返回值，准备当前场景所需前提。
        when(repository.findForExport(any())).thenReturn(List.of(new AuditLogEntry(1L,
                // 传入约定的文本或状态常量、9L、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "01ARZ3NDEKTSV4RRFFQ69G5FAV", 9L, "PLATFORM_ADMIN", "=HYPERLINK(\"x\")",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、空值，按上方方法或记录构造器的参数顺序绑定。
                " AUDIT", "+cmd", "@SUM(1)", "-1+2", null,
                // 传入LocalDateTime经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
                LocalDateTime.of(2026, 10, 20, 0, 0))));
        // 设定模拟依赖对生成业务记录使用的唯一主键的返回值，准备当前场景所需前提。
        when(storage.nextId()).thenReturn(100L);
        // 取得AtomicReference对象，保存为generated供后续使用。
        AtomicReference<String> generated = new AtomicReference<>();
        // 设定模拟依赖对审计导出后台任务依赖交互的返回值，准备当前场景所需前提。
        doAnswer(invocation -> {
            // 向generated更新测试状态或当前值。
            generated.set(Files.readString(invocation.getArgument(1, Path.class)));
            // 返回空值。
            return null;
        // 传入目标 Java 类型，供数据库列转换、反射检查或模拟依赖匹配使用。
        }).when(storage).put(eq("audit-export/77.csv"), any(Path.class), eq("text/csv; charset=utf-8"));
        // 设定模拟依赖对把运行中的导出任务关联文件并标记完成的返回值，准备当前场景所需前提。
        when(repository.completeExport(eq(77L), eq(100L), any())).thenReturn(false);
        // 取得审计导出后台任务对象，保存为被测审计导出后台任务供后续使用。
        AuditExportWorkerService worker = new AuditExportWorkerService(repository, storage, new ObjectMapper());

        // 传入被测审计导出后台任务中的poll，对应上方调用或结果构造中的参数。
        worker.poll();

        // 验证写入权限快照及其缓存有效期已按预期执行。
        verify(storage).put(eq("audit-export/77.csv"), any(Path.class), eq("text/csv; charset=utf-8"));
        // 取得generated中的get，保存为csv供后续使用。
        String csv = generated.get();
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(csv).contains("\"'=HYPERLINK(\"\"x\"\")\"");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(csv).contains("\"'+cmd\"").contains("\"'@SUM(1)\"").contains("\"'-1+2\"");
        // 验证删除审计导出后台任务记录已按预期执行。
        verify(storage).delete("audit-export/77.csv");
        // 验证删除metadata已按预期执行。
        verify(storage).deleteMetadata(100L);
        // 验证fail已按预期执行。
        verify(storage).fail(100L);
        // 验证将导出任务标记失败并记录允许的错误码已按预期执行。
        verify(repository).failExport(77L, "EXPORT_COMPLETION_CONFLICT");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 expiredExportMetadataMustBeDeletedBeforeJobIsMarkedExpired：验证关键调用顺序。
    void expiredExportMetadataMustBeDeletedBeforeJobIsMarkedExpired() {
        // 创建审计日志数据仓储的模拟对象，用于隔离依赖并控制测试输入。
        AuditLogRepository repository = mock(AuditLogRepository.class);
        // 创建文件对象存储服务的模拟对象，用于隔离依赖并控制测试输入。
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        // 设定模拟依赖对批量查询需要清理的过期导出记录的返回值，准备当前场景所需前提。
        when(repository.findExpiredExports(50)).thenReturn(List.of(
                // 传入ExpiredAuditExport对象，对应上方调用或结果构造中的参数。
                new AuditLogRepository.ExpiredAuditExport(77L, 100L, "bucket", "audit-export/77.csv")));
        // 设定模拟依赖对条件更新导出记录为已过期的返回值，准备当前场景所需前提。
        when(repository.markExpired(77L)).thenReturn(true);

        // 传入审计导出后台任务对象，对应上方调用或结果构造中的参数。
        new AuditExportWorkerService(repository, storage, new ObjectMapper()).cleanupExpired();

        // 取得当前表达式确定的业务值，保存为order供后续使用。
        InOrder order = inOrder(storage, repository);
        // 验证删除审计导出后台任务记录已按预期执行。
        order.verify(storage).delete("audit-export/77.csv");
        // 验证删除metadata已按预期执行。
        order.verify(storage).deleteMetadata(100L);
        // 验证条件更新导出记录为已过期已按预期执行。
        order.verify(repository).markExpired(77L);
    }
}
