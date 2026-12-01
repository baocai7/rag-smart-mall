// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 内容版本状态、解析分块统计、故障和发布时间。
public record KnowledgeVersionSummary(
        // 声明或接收 id：记录标识。
        long id,
        // 声明或接收 sourceId：知识源标识。
        long sourceId,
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
}
