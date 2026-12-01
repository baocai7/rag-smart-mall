// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 FileObjectLifecycleService：用独立事务记录文件 UPLOADING、ACTIVE、FAILED 和 DELETED 状态，外层失败时仍保留真实上传状态。
import com.example.smartmall.file.application.FileObjectLifecycleService;
// 引入 FileObjectWriteRepository：文件上传、激活、失败与逻辑删除元数据写入端口。
import com.example.smartmall.file.domain.FileObjectWriteRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证用独立事务记录文件 UPLOADING、ACTIVE、FAILED 和 DELETED 状态，外层失败时仍保留真实上传状态的正常路径、边界与失败保护。
class FileObjectLifecycleServiceTests {
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final FileObjectWriteRepository repository = mock(FileObjectWriteRepository.class);
    // 建立 lifecycle（文件状态迁移服务）：FileObjectLifecycleService 数据。
    private final FileObjectLifecycleService lifecycle = new FileObjectLifecycleService(repository);

    // 标记独立业务场景测试。
    @Test
    // 验证逻辑删除必须命中允许的 ACTIVE 元数据迁移。
    void deletionRequiresAnActiveMetadataTransition() {
        // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；本场景返回 成立。
        when(repository.markDeleted(42L)).thenReturn(true);

        // 删除精确指定的对象或标记文件元数据已删除。
        lifecycle.delete(42L);

        // 确认发生预期调用：以精确身份和允许状态为条件登记文件逻辑删除。
        verify(repository).markDeleted(42L);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证逻辑删除条件更新未命中时报告并发或不存在的状态冲突。
    void deletionReportsConcurrentOrMissingStateChange() {
        // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；本场景返回 不成立。
        when(repository.markDeleted(42L)).thenReturn(false);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> lifecycle.delete(42L))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 断言固定错误消息为 "File object state changed before deletion."。
                .hasMessage("File object state changed before deletion.");
    }
}
