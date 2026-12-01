// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 管理端增量索引任务的分页数据与总数。
public record ProductIndexJobPage(
        // 声明或传递items（结果列表），保持调用参数与当前业务范围一致。
        List<ProductIndexJobSummary> items,
        // 声明或传递total（检索总数），保持调用参数与当前业务范围一致。
        long total,
        // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
        int page,
        // 声明或传递size（每页条数），保持调用参数与当前业务范围一致。
        int size) {
}
