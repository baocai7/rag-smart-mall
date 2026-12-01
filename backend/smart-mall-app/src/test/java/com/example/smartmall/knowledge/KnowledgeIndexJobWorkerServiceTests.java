// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 eq：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 KnowledgeIndexJobWorkerService：校验 worker 身份和领取批量，在事务内领取任务或续租，租约失效时拒绝继续。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证校验 worker 身份和领取批量，在事务内领取任务或续租，租约失效时拒绝继续的正常路径、边界与失败保护。
class KnowledgeIndexJobWorkerServiceTests {

    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    // 保存当前接口依赖的业务服务供当前对象复用。
    private final KnowledgeIndexJobWorkerService service =
            // 提供当前测试或业务映射需要的具体数据样本：KnowledgeIndexJobWorkerService 数据。
            new KnowledgeIndexJobWorkerService(repository);

    // 标记独立业务场景测试。
    @Test
    // 测试 claimsWithNormalizedWorkerAndBoundedLimit：查询或后台处理数量始终有界。
    void claimsWithNormalizedWorkerAndBoundedLimit() {
        // 模拟 锁定并领取到期任务，对失效执行重领计入共享预算。
        when(repository.claimBatch(eq("worker-a"), eq(2), any(), any()))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(List.of(new KnowledgeIndexJobClaim(7L, "KB-7", 8L,
                        // 声明 0，承载当前方法或结果结构的对应业务数据。
                        KnowledgeIndexStage.PARSE, 0, null)));

        // 检查当前接口依赖的业务服务中的本 worker 持有的任务领取凭据；要求数量为 1。
        assertThat(service.claim(" worker-a ", 2)).hasSize(1);
        // 确认发生预期调用：锁定并领取到期任务，对失效执行重领计入共享预算。
        verify(repository).claimBatch(eq("worker-a"), eq(2), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsInvalidWorkerAndBatchBeforeRepositoryCall：非法输入在触及后续业务副作用前被拒绝。
    void rejectsInvalidWorkerAndBatchBeforeRepositoryCall() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.claim(" ", 1))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.VALIDATION_FAILED。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.claim("worker-a", 101))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsHeartbeatWhenLeaseWasLost：租约领取、失效与旧持有者隔离符合约定。
    void rejectsHeartbeatWhenLeaseWasLost() {
        // 模拟 仅为当前持有且未过期的 worker 租约续期；本场景返回 不成立。
        when(repository.heartbeat(eq(7L), eq("worker-a"), any(), any())).thenReturn(false);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.heartbeat(7L, "worker-a"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }
}
