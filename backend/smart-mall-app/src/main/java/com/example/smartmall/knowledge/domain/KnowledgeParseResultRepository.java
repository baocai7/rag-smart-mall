// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 定义KnowledgeParse的持久化访问契约。
public interface KnowledgeParseResultRepository {

    // 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析。
    boolean markParsing(long jobId, long versionId, String workerId, LocalDateTime now);

    // 保存解析器版本及页数字符数，任务推进到分块阶段。
    boolean recordSuccess(long jobId, long versionId, String workerId, String parserVersion,
            // 声明或接收 pageCount：文档页数；charCount：文档字符数；now：当前 UTC 时间。
            int pageCount, int charCount, LocalDateTime now);

    // 保存解析统计并把无法自动提取正文的文档标记为需人工复核。
    boolean recordNeedsReview(long jobId, long versionId, String workerId, String errorCode,
            // 声明或接收 errorMessage：可对外展示的错误说明；parserVersion：文档解析器版本标识；pageCount：文档页数；charCount：文档字符数。
            String errorMessage, String parserVersion, int pageCount, int charCount,
            // 声明或接收 now：当前 UTC 时间。
            LocalDateTime now);

    // 在有效 worker 租约保护下保存固定解析失败码和说明。
    boolean recordFailure(long jobId, long versionId, String workerId, String errorCode,
            // 声明或接收 errorMessage：可对外展示的错误说明；now：当前 UTC 时间。
            String errorMessage, LocalDateTime now);
}
