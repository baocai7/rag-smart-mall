// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeIndexJobRetryResult：重试请求受理后的任务状态和下次可执行时间。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 对外响应结构：KnowledgeIndexJobRetry；标识以接口约定格式输出。
public record KnowledgeIndexJobRetryResponse(
        // 声明或接收 jobId：索引任务标识。
        String jobId,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 nextRetryAt：允许下次重试的时间。
        LocalDateTime nextRetryAt) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeIndexJobRetryResponse from(KnowledgeIndexJobRetryResult result) {
        // 返回KnowledgeIndexJobRetryResponse 数据。
        return new KnowledgeIndexJobRetryResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.jobId()), result.status(), result.nextRetryAt());
    }
}
