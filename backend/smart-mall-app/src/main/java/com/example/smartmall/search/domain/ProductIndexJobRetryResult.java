// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

// 人工重试受理后的任务标识、等待状态和下次重试时间。
public record ProductIndexJobRetryResult(
        // 声明或传递jobId（索引任务标识），保持调用参数与当前业务范围一致。
        long jobId,
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递nextRetryAt（人工重试计划时间），保持调用参数与当前业务范围一致。
        LocalDateTime nextRetryAt) {
}
