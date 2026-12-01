// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 对外响应结构：KnowledgeIndexJob；标识以接口约定格式输出。
public record KnowledgeIndexJobResponse(
        // 声明或接收 id：记录标识。
        String id,
        // 声明或接收 jobNo：索引任务业务编号。
        String jobNo,
        // 声明或接收 versionId：知识版本标识。
        String versionId,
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


    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeIndexJobResponse from(KnowledgeIndexJobSummary job) {
        // 计算并保存 failure（捕获的失败）：只把允许的完整历史错误码映射为固定公开诊断。
        var failure = KnowledgeFailureSummary.fromStoredCode(job.errorCode());
        // 返回KnowledgeIndexJobResponse 数据。
        return new KnowledgeIndexJobResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(job.id()),
                // 传入job的索引任务业务编号，供当前对象映射或边界校验使用。
                job.jobNo(),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(job.versionId()),
                // 传入job的索引流水线阶段，供当前对象映射或边界校验使用。
                job.stage(),
                // 传入job的业务状态，供当前对象映射或边界校验使用。
                job.status(),
                // 传入job的索引任务完成百分比，供当前对象映射或边界校验使用。
                job.progressPercent(),
                // 传入job的已消耗的重试次数，供当前对象映射或边界校验使用。
                job.retryCount(),
                // 传入job的最大重试预算，供当前对象映射或边界校验使用。
                job.maxRetry(),
                // 传入捕获的失败的业务编码或错误码，供当前对象映射或边界校验使用。
                failure.code(),
                // 传入捕获的失败的错误说明，供当前对象映射或边界校验使用。
                failure.message(),
                // 传入job的开始时间，供当前对象映射或边界校验使用。
                job.startedAt(),
                // 传入job的完成时间，供当前对象映射或边界校验使用。
                job.finishedAt(),
                // 传入job的创建时间，供当前对象映射或边界校验使用。
                job.createdAt(),
                // 传入job的最近更新时间，供当前对象映射或边界校验使用。
                job.updatedAt());
    }
}
