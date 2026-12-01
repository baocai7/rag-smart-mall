// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 eq：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 KnowledgeIndexJobStageService：校验流水线只能前进一步，通过 worker、当前阶段和租约条件原子推进进度。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeIndexStageException：索引任务试图越级或逆序推进时使用的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStageException;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证校验流水线只能前进一步，通过 worker、当前阶段和租约条件原子推进进度的正常路径、边界与失败保护。
class KnowledgeIndexJobStageServiceTests {

    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeIndexJobStageService 数据。
    private final KnowledgeIndexJobStageService service = new KnowledgeIndexJobStageService(repository);

    // 标记独立业务场景测试。
    @Test
    // 验证合法相邻阶段通过比较更新只推进一次。
    void advancesOneStageWithCompareAndSet() {
        // 模拟 按任务、worker、有效租约及预期阶段比较更新下一阶段。
        when(repository.advanceStage(eq(88146004L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any())).thenReturn(true);

        // 检查校验相邻阶段关系及进度范围，按预期当前阶段推进流水线，下方断言限定预期状态或数据。
        assertThat(service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                // 声明 15，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.PARSE, 15)).isEqualTo(KnowledgeIndexStage.PARSE);
        // 确认发生预期调用：按任务、worker、有效租约及预期阶段比较更新下一阶段。
        verify(repository).advanceStage(eq(88146004L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsSkippedStageBeforeWriting：非法输入或不允许的状态不会进入后续写入。
    void rejectsSkippedStageBeforeWriting() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PARSE,
                // 声明 35，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.EMBED, 35))
                // 断言异常或对象类型为 KnowledgeIndexStageException.class。
                .isInstanceOf(KnowledgeIndexStageException.class);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证数据库未命中预期阶段时向调用方报告并发状态冲突。
    void reportsCompareAndSetConflict() {
        // 模拟 按任务、worker、有效租约及预期阶段比较更新下一阶段。
        when(repository.advanceStage(eq(88146004L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any())).thenReturn(false);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                // 声明 15，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.PARSE, 15))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsInvalidProgressBeforeWriting：非法输入在触及后续业务副作用前被拒绝。
    void rejectsInvalidProgressBeforeWriting() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                // 声明 101，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.PARSE, 101))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.VALIDATION_FAILED。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
