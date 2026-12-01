// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Application diagnostics, not a public wire DTO. Totals describe the bounded fusion window. */
// 商品两路融合结果和分路耗时；总数只代表固定融合窗口，不能当成全商品目录的精确总数。
public record HybridProductSearchResult(List<Hit> items, int candidateTotal, long bm25Total,
        // 声明或传递page（页码或单路结果页）、pageSize（每页条数）、mode（实际检索模式）、degradation（模型召回降级原因），保持调用参数与当前业务范围一致。
        int page, int pageSize, Mode mode, Degradation degradation,
        // 声明或传递keywordMillis（关键词检索耗时）、semanticMillis（向量检索耗时）、totalMillis（检索总耗时），保持调用参数与当前业务范围一致。
        long keywordMillis, long semanticMillis, long totalMillis) {
    // 复制结果列表并校验候选窗口、分页、模式、降级原因和耗时之间的一致性。
    public HybridProductSearchResult {
        // 将结果列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        items = List.copyOf(items);
        // 候选总数限定0到100；返回条数不能超过页大小，BM25总数和分路耗时均不能为负。
        if (candidateTotal < 0 || candidateTotal > ProductSearchQuery.VECTOR_CANDIDATE_WINDOW
                || bm25Total < 0 || page < 1 || pageSize < 1 || pageSize > 100 || items.size() > pageSize
                // 实际模式必须存在；HYBRID恰好对应没有降级原因，关键词回退则必须说明降级原因。
                || mode == null || (mode == Mode.HYBRID) != (degradation == null)
                // 关键词、语义和总耗时都必须非负。
                || keywordMillis < 0 || semanticMillis < 0 || totalMillis < 0) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Hybrid search result is invalid.");
        }
    }

    // 声明融合结果仅覆盖有界候选窗口，因此不能当成全目录精确总数。
    public boolean totalIsExact() { return false; }

    // 根据页码、每页条数与当前结果总数判断是否还有下一页。
    public boolean hasNext() { return (long) page * pageSize < candidateTotal; }

    // 固定枚举含义：HYBRID：双路融合；BM25_FALLBACK：向量不可用后的关键词回退。
    public enum Mode { HYBRID, BM25_FALLBACK }

    // 固定枚举含义：EMBEDDING_UNAVAILABLE：模型服务不可用；EMBEDDING_QUOTA_EXHAUSTED：查询模型配额耗尽；EMBEDDING_DIMENSION_MISMATCH：向量与索引维度不一致。
    public enum Degradation { EMBEDDING_UNAVAILABLE, EMBEDDING_QUOTA_EXHAUSTED, EMBEDDING_DIMENSION_MISMATCH }

    // 已融合的商品命中及其RRF分数和渠道贡献。
    public record Hit(ProductSearchHit product, double rrfScore,
            // 声明或传递contributions（各渠道排名贡献），保持调用参数与当前业务范围一致。
            List<HybridSearchRanker.Contribution> contributions) {
        // 每个融合命中必须有商品投影、有限正RRF分数，并复制其贡献列表。
        public Hit {
            // 缺少商品或RRF分数非有限/非正时拒绝构造融合命中。
            if (product == null || !Double.isFinite(rrfScore) || rrfScore <= 0) {
                // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
                throw new IllegalArgumentException("Fused product hit is invalid.");
            }
            // 将各渠道排名贡献保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
            contributions = List.copyOf(contributions);
        }
    }
}
