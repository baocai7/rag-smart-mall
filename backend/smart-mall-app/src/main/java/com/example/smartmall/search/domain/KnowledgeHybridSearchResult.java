// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入哈希集合，用于检查标识去重。
import java.util.HashSet;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Parallel BM25/kNN candidates and timing diagnostics; fusion is a separate policy. */
// 保存知识BM25与kNN候选、各路命中数、耗时和模型降级原因；去重候选数按分块ID统计。
public record KnowledgeHybridSearchResult(List<KnowledgeSearchHit> keywordHits,
        // 声明或传递semanticHits（向量命中）、keywordTotal（关键词命中总数）、semanticTotal（向量候选总数），保持调用参数与当前业务范围一致。
        List<KnowledgeSearchHit> semanticHits, long keywordTotal, long semanticTotal,
        // 声明或传递keywordMillis（关键词检索耗时）、semanticMillis（向量检索耗时）、totalMillis（检索总耗时）、degradation（模型召回降级原因），保持调用参数与当前业务范围一致。
        long keywordMillis, long semanticMillis, long totalMillis, Degradation degradation) {
    // 校验两路候选与计数、耗时边界，再对结果列表做防御性复制。
    public KnowledgeHybridSearchResult {
        // 每路知识候选最多10条，总数不能小于实际候选数，所有耗时不得为负。
        if (keywordHits == null || semanticHits == null || keywordHits.size() > 10
                || semanticHits.size() > 10 || keywordTotal < keywordHits.size()
                || semanticTotal < semanticHits.size() || keywordMillis < 0 || semanticMillis < 0
                // 检索总耗时也必须非负，不能构造无效诊断结果。
                || totalMillis < 0) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Knowledge hybrid search result is invalid.");
        }
        // 将关键词命中保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        keywordHits = List.copyOf(keywordHits);
        // 将向量命中保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        semanticHits = List.copyOf(semanticHits);
    }

    // 传递有界窗口内候选数量，用于当前结果组装或下一步核验。
    public int candidateCount() {
        // 建立本批扫描的商品ID列表去重集合，用于检测重复标识或分块序号。
        var ids = new HashSet<String>();
        // 传递知识分块文档标识，用于当前结果组装或下一步核验。
        keywordHits.forEach(hit -> ids.add(hit.chunkId()));
        // 传递知识分块文档标识，用于当前结果组装或下一步核验。
        semanticHits.forEach(hit -> ids.add(hit.chunkId()));
        // 返回每页条数。
        return ids.size();
    }

    // 向量生成不可用、额度耗尽或维度不一致等固定降级原因。
    public enum Degradation {
        // EMBEDDING_UNAVAILABLE表示模型服务不可用。
        EMBEDDING_UNAVAILABLE,
        // EMBEDDING_QUOTA_EXHAUSTED表示查询模型配额耗尽。
        EMBEDDING_QUOTA_EXHAUSTED,
        // EMBEDDING_DIMENSION_MISMATCH表示向量与索引维度不一致。
        EMBEDDING_DIMENSION_MISMATCH
    }
}
