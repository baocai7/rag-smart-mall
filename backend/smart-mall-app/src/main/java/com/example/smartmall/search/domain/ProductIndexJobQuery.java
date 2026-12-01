// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 管理端增量索引任务的商品、任务类型、状态、阶段及分页过滤条件。
public record ProductIndexJobQuery(
        // 声明或传递productId（商品标识），保持调用参数与当前业务范围一致。
        Long productId,
        // 声明或传递jobType（索引任务类型），保持调用参数与当前业务范围一致。
        String jobType,
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递stage（索引任务处理阶段），保持调用参数与当前业务范围一致。
        String stage,
        // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
        int page,
        // 声明或传递size（每页条数），保持调用参数与当前业务范围一致。
        int size) {
}
