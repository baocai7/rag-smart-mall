// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionSummary：内容版本状态、解析分块统计、故障和发布时间。
import com.example.smartmall.knowledge.domain.KnowledgeVersionSummary;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 对外响应结构：KnowledgeVersion；标识以接口约定格式输出。
public record KnowledgeVersionResponse(
        // 声明或接收 id：记录标识。
        String id,
        // 声明或接收 sourceId：知识源标识。
        String sourceId,
        // 声明或接收 versionNo：知识内容版本序号。
        int versionNo,
        // 声明或接收 contentHash：内容摘要。
        String contentHash,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 parserVersion：文档解析器版本标识。
        String parserVersion,
        // 声明或接收 pageCount：文档页数。
        int pageCount,
        // 声明或接收 charCount：文档字符数。
        int charCount,
        // 声明或接收 chunkCount：知识片段数量。
        int chunkCount,
        // 声明或接收 errorCode：稳定业务错误码。
        String errorCode,
        // 声明或接收 errorMessage：可对外展示的错误说明。
        String errorMessage,
        // 声明或接收 publishedAt：发布时间。
        LocalDateTime publishedAt,
        // 声明或接收 createdAt：创建时间。
        LocalDateTime createdAt,
        // 声明或接收 updatedAt：最近更新时间。
        LocalDateTime updatedAt) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeVersionResponse from(KnowledgeVersionSummary version) {
        // 计算并保存 failure（捕获的失败）：只把允许的完整历史错误码映射为固定公开诊断。
        var failure = KnowledgeFailureSummary.fromStoredCode(version.errorCode());
        // 返回KnowledgeVersionResponse 数据。
        return new KnowledgeVersionResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(version.id()),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(version.sourceId()),
                // 传入版本信息的知识内容版本序号，供当前对象映射或边界校验使用。
                version.versionNo(),
                // 传入版本信息的内容摘要，供当前对象映射或边界校验使用。
                version.contentHash(),
                // 传入版本信息的业务状态，供当前对象映射或边界校验使用。
                version.status(),
                // 传入版本信息的文档解析器版本标识，供当前对象映射或边界校验使用。
                version.parserVersion(),
                // 传入版本信息的文档页数，供当前对象映射或边界校验使用。
                version.pageCount(),
                // 传入版本信息的文档字符数，供当前对象映射或边界校验使用。
                version.charCount(),
                // 传入版本信息的知识片段数量，供当前对象映射或边界校验使用。
                version.chunkCount(),
                // 传入捕获的失败的业务编码或错误码，供当前对象映射或边界校验使用。
                failure.code(),
                // 传入捕获的失败的错误说明，供当前对象映射或边界校验使用。
                failure.message(),
                // 传入版本信息的发布时间，供当前对象映射或边界校验使用。
                version.publishedAt(),
                // 传入版本信息的创建时间，供当前对象映射或边界校验使用。
                version.createdAt(),
                // 传入版本信息的最近更新时间，供当前对象映射或边界校验使用。
                version.updatedAt());
    }
}
