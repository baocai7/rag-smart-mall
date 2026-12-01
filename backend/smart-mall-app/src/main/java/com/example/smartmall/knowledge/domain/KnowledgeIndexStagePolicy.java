// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Map：集合、可选值及数据校验。
import java.util.Map;

// 用明确的相邻阶段表约束索引状态推进，并要求 DONE 且验证通过才具备激活资格。
public final class KnowledgeIndexStagePolicy {

    // 使用 Map 的 of 处理当前参数，结果用于本段业务约束校验。
    private static final Map<KnowledgeIndexStage, KnowledgeIndexStage> NEXT = Map.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.PENDING, KnowledgeIndexStage.PARSE,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.PARSE, KnowledgeIndexStage.SPLIT,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.SPLIT, KnowledgeIndexStage.EMBED,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.EMBED, KnowledgeIndexStage.WRITE_ES,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.WRITE_ES, KnowledgeIndexStage.VERIFY,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.VERIFY, KnowledgeIndexStage.SWITCH_ALIAS,
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            KnowledgeIndexStage.SWITCH_ALIAS, KnowledgeIndexStage.DONE);

    // 构造KnowledgeIndexStagePolicy，保存依赖或校验数据快照，供后续业务处理使用。
    private KnowledgeIndexStagePolicy() {
    }

    // 只允许从当前索引阶段进入直接后继阶段，拒绝跳步和倒退。
    public static KnowledgeIndexStage advance(KnowledgeIndexStage current,
            // 声明 requested，承载当前方法或结果结构的对应业务数据。
            KnowledgeIndexStage requested) {
        // 根据本次读取的当前状态判断是否进入本分支（current == null || requested == null || NEXT.get(current) != requested)）。
        if (current == null || requested == null || NEXT.get(current) != requested) {
            // 向上层传播本次失败，避免报告业务成功。
            throw new KnowledgeIndexStageException(
                    "Knowledge index job must advance one stage at a time.");
        }
        // 返回requested。
        return requested;
    }

    // 仅 DONE 且验证通过的流水线具有版本激活资格。
    public static boolean activationEligible(KnowledgeIndexStage stage,
            // 声明 verificationPassed，承载当前方法或结果结构的对应业务数据。
            boolean verificationPassed) {
        // 返回stage == KnowledgeIndexStage.DONE && verificationPassed（索引流水线阶段）。
        return stage == KnowledgeIndexStage.DONE && verificationPassed;
    }
}
