// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 定义含原始页码、正文和摘要的分块结果的持久化访问契约。
public interface KnowledgeChunkWriteRepository {

    /**
     * Registers verified ES chunks idempotently. Existing rows must describe the same payload;
     * mismatches are rejected instead of being silently overwritten.
     */
    // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
    void registerIndexed(long sourceId, long versionId, List<KnowledgeIndexedChunk> chunks,
            // 声明或接收 indexedAt：索引登记时间。
            LocalDateTime indexedAt);
}
