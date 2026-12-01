// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

// 管理端可读的单次搜索统计摘要，仅包含查询指纹而不包含原始搜索文本。
public record SearchAnalyticsEntry(
        // 声明或传递id（业务标识），保持调用参数与当前业务范围一致。
        long id,
        // 声明或传递queryFingerprint（脱敏查询指纹），保持调用参数与当前业务范围一致。
        String queryFingerprint,
        // 声明或传递outcome（本次操作结果），保持调用参数与当前业务范围一致。
        String outcome,
        // 声明或传递mode（实际检索模式），保持调用参数与当前业务范围一致。
        String mode,
        // 声明或传递hitCount（展示命中条数），保持调用参数与当前业务范围一致。
        long hitCount,
        // 声明或传递total（检索总数），保持调用参数与当前业务范围一致。
        long total,
        // 声明或传递latencyMs（响应耗时毫秒数），保持调用参数与当前业务范围一致。
        int latencyMs,
        // 声明或传递traceId（日志追踪标识），保持调用参数与当前业务范围一致。
        String traceId,
        // 声明或传递createdAt（创建时间），保持调用参数与当前业务范围一致。
        LocalDateTime createdAt) {
}
