// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 封装KnowledgeSource查询的一页条目、总条数及分页边界。
public record KnowledgeSourcePage(
        // 声明或接收 items：本页返回条目。
        List<KnowledgeSourceSummary> items,
        // 声明或接收 total：总量。
        long total,
        // 声明或接收 page：页码。
        int page,
        // 声明或接收 size：每页条数。
        int size) {

    // 构造KnowledgeSourcePage，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeSourcePage {
        // 保存集合不可变副本，避免外部修改已经核验的业务快照。
        items = items == null ? List.of() : List.copyOf(items);
    }
}
