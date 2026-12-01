// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

// 管理端展示的增量索引任务摘要，包含关联商品和事件、阶段进度、重试、目标版本与时间。
public record ProductIndexJobSummary(
        // 声明或传递id（业务标识），保持调用参数与当前业务范围一致。
        long id,
        // 声明或传递jobNo（索引任务编号），保持调用参数与当前业务范围一致。
        String jobNo,
        // 声明或传递jobType（索引任务类型），保持调用参数与当前业务范围一致。
        String jobType,
        // 声明或传递productId（商品标识），保持调用参数与当前业务范围一致。
        long productId,
        // 声明或传递outboxEventId（关联商品事件标识），保持调用参数与当前业务范围一致。
        Long outboxEventId,
        // 声明或传递stage（索引任务处理阶段），保持调用参数与当前业务范围一致。
        String stage,
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递progressPercent（任务完成百分比），保持调用参数与当前业务范围一致。
        int progressPercent,
        // 声明或传递retryCount（累计重试次数），保持调用参数与当前业务范围一致。
        int retryCount,
        // 声明或传递maxRetry（最大重试次数），保持调用参数与当前业务范围一致。
        int maxRetry,
        // 声明或传递targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
        Long targetVersion,
        // 声明或传递errorCode（固定错误码），保持调用参数与当前业务范围一致。
        String errorCode,
        // 声明或传递errorMessage（安全错误说明），保持调用参数与当前业务范围一致。
        String errorMessage,
        // 声明或传递startedAt（分路开始时间），保持调用参数与当前业务范围一致。
        LocalDateTime startedAt,
        // 声明或传递finishedAt（终态完成时间），保持调用参数与当前业务范围一致。
        LocalDateTime finishedAt,
        // 声明或传递createdAt（创建时间），保持调用参数与当前业务范围一致。
        LocalDateTime createdAt,
        // 声明或传递updatedAt（最后更新时间），保持调用参数与当前业务范围一致。
        LocalDateTime updatedAt) {
}
