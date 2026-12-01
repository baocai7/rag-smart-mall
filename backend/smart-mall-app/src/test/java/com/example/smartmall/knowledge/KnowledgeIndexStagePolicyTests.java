// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeIndexStageException：索引任务试图越级或逆序推进时使用的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStageException;
// 引入 KnowledgeIndexStagePolicy：用明确的相邻阶段表约束索引状态推进，并要求 DONE 且验证通过才具备激活资格。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStagePolicy;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证用明确的相邻阶段表约束索引状态推进，并要求 DONE 且验证通过才具备激活资格的正常路径、边界与失败保护。
class KnowledgeIndexStagePolicyTests {

    // 标记独立业务场景测试。
    @Test
    // 验证索引阶段只按预先定义的相邻阶段顺序推进。
    void advancesOnlyThroughThePersistedPipelineOrder() {
        // 计算并保存 current（本次读取的当前状态）：KnowledgeIndexStage.PENDING。
        KnowledgeIndexStage current = KnowledgeIndexStage.PENDING;
        // 逐项处理KnowledgeIndexStage.values()，当前项为 next（next）。
        for (KnowledgeIndexStage next : KnowledgeIndexStage.values()) {
            // 条件 next == KnowledgeIndexStage.PENDING) 决定当前分支。
            if (next == KnowledgeIndexStage.PENDING) {
                // 跳过当前不需要处理的条目，继续检查后续候选。
                continue;
            }
            // 更新 current（本次读取的当前状态）为校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
            current = KnowledgeIndexStagePolicy.advance(current, next);
        }
        // 检查本次读取的当前状态；要求精确等于 KnowledgeIndexStage.DONE。
        assertThat(current).isEqualTo(KnowledgeIndexStage.DONE);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsSkippedStageAndBackwardMovement：非法输入或不允许的状态不会进入后续写入。
    void rejectsSkippedStageAndBackwardMovement() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> KnowledgeIndexStagePolicy.advance(
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                KnowledgeIndexStage.PARSE, KnowledgeIndexStage.EMBED))
                // 断言异常或对象类型为 KnowledgeIndexStageException.class。
                .isInstanceOf(KnowledgeIndexStageException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> KnowledgeIndexStagePolicy.advance(
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.PARSE))
                // 断言异常或对象类型为 KnowledgeIndexStageException.class。
                .isInstanceOf(KnowledgeIndexStageException.class);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证只有验证通过且流水线 DONE 的任务才具备版本激活资格。
    void onlyVerifiedDoneJobsMayActivateKnowledgeVersion() {
        // 检查仅 DONE 且验证通过的流水线具有版本激活资格，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                // 声明 true，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.VERIFY, true)).isFalse();
        // 检查仅 DONE 且验证通过的流水线具有版本激活资格，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                // 声明 false，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.DONE, false)).isFalse();
        // 检查仅 DONE 且验证通过的流水线具有版本激活资格，下方断言限定预期状态或数据。
        assertThat(KnowledgeIndexStagePolicy.activationEligible(
                // 声明 true，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.DONE, true)).isTrue();
    }
}
