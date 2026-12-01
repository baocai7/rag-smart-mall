// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeIndexRetryPolicy：只允许预算内的失败任务重试，计算从 30 秒起且受上限约束的指数退避。
import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证只允许预算内的失败任务重试，计算从 30 秒起且受上限约束的指数退避的正常路径、边界与失败保护。
class KnowledgeIndexRetryPolicyTests {

    // 标记独立业务场景测试。
    @Test
    // 测试 retriesOnlyFailedJobsWithinConfiguredBudget：失败重试和对象删除次数不能超过持久化预算。
    void retriesOnlyFailedJobsWithinConfiguredBudget() {
        // 检查仅失败态且未耗尽重试预算的任务允许再次调度，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 0, 3)).isTrue();
        // 检查仅失败态且未耗尽重试预算的任务允许再次调度，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 2, 3)).isTrue();
        // 检查仅失败态且未耗尽重试预算的任务允许再次调度，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 3, 3)).isFalse();
        // 检查仅失败态且未耗尽重试预算的任务允许再次调度，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexRetryPolicy.canRetry("SUCCEEDED", 0, 3)).isFalse();
        // 检查仅失败态且未耗尽重试预算的任务允许再次调度，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", -1, 3)).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 exponentialDelayIsBounded：查询或后台处理数量始终有界。
    void exponentialDelayIsBounded() {
        // 检查计算有上限的指数退避时长，限制重复依赖调用；要求精确等于 Duration.ofSeconds(30)。
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(0)).isEqualTo(Duration.ofSeconds(30));
        // 检查计算有上限的指数退避时长，限制重复依赖调用；要求精确等于 Duration.ofSeconds(120)。
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(2)).isEqualTo(Duration.ofSeconds(120));
        // 检查计算有上限的指数退避时长，限制重复依赖调用；要求精确等于 Duration.ofMinutes(15)。
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(10)).isEqualTo(Duration.ofMinutes(15));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> KnowledgeIndexRetryPolicy.delayBeforeRetry(-1))
                // 断言异常或对象类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }
}
