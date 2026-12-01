// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 发布前核验所需的知识源、版本、索引版本及完整片段快照。
public record KnowledgeVersionPublication(long versionId, long sourceId, int sourceVersion,
        // 声明或接收 status：业务状态；sourceStatus：知识源启停状态；indexVersion：可读索引版本；chunkCount：知识片段数量；chunks：知识片段集合。
        String status, String sourceStatus, int indexVersion, int chunkCount, List<KnowledgeIndexedChunk> chunks) {
    // 构造KnowledgeVersionPublication，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionPublication {
        // 保存集合不可变副本，避免外部修改已经核验的业务快照。
        chunks = List.copyOf(chunks);
    }
}
