// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 索引任务阶段、进度、重试预算、故障和时间信息。
public record KnowledgeIndexJobSummary(
        // 声明或接收 id：记录标识。
        long id,
        // 声明或接收 jobNo：索引任务业务编号。
        String jobNo,
        // 声明或接收 versionId：知识版本标识。
        long versionId,
        // 声明或接收 stage：索引流水线阶段。
        String stage,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 progressPercent：索引任务完成百分比。
        int progressPercent,
        // 声明或接收 retryCount：已消耗的重试次数。
        int retryCount,
        // 声明或接收 maxRetry：最大重试预算。
        int maxRetry,
        // 声明或接收 errorCode：稳定业务错误码。
        String errorCode,
        // 声明或接收 errorMessage：可对外展示的错误说明。
        String errorMessage,
        // 声明或接收 startedAt：开始时间。
        LocalDateTime startedAt,
        // 声明或接收 finishedAt：完成时间。
        LocalDateTime finishedAt,
        // 声明或接收 createdAt：创建时间。
        LocalDateTime createdAt,
        // 声明或接收 updatedAt：最近更新时间。
        LocalDateTime updatedAt) {
}
