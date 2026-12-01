// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Bounded results from one knowledge retriever. */
// 单路知识召回结果，最多10条且分块ID唯一，每条命中必须来自声明的召回渠道。
public record KnowledgeSearchPage(List<KnowledgeSearchHit> items, long total,
        // 声明或传递totalIsExact（总数是否精确）、retriever（召回渠道），保持调用参数与当前业务范围一致。
        boolean totalIsExact, KnowledgeSearchRetriever retriever) {
    // 校验单路知识召回页，并复制命中列表，保持渠道和计数一致性。
    public KnowledgeSearchPage {
        // 最多10条；总数不少于实际条数，所有命中渠道一致，分块ID不得重复。
        if (items == null || items.size() > 10 || total < items.size() || retriever == null
                || items.stream().anyMatch(item -> item == null || item.retriever() != retriever)
                || items.stream().map(KnowledgeSearchHit::chunkId).distinct().count() != items.size()) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Knowledge search page is invalid.");
        }
        // 将结果列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        items = List.copyOf(items);
    }
}
