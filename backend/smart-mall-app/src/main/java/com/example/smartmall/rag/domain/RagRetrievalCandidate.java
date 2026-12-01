package com.example.smartmall.rag.domain;

/** Request-local candidate evidence; content is used for citation validation and is never persisted. */
// 请求内临时候选：命中统计和正文用于引用校验，原始正文不随命中统计持久化。
// 字段 hit：候选的脱敏检索统计快照。
// 字段 content：消息或提示词正文，供对应业务读取。
// 字段 sourceTitle：用于展示引用的来源标题。
// 字段 sourceVersion：对应知识来源版本号。
public record RagRetrievalCandidate(RetrievalHitSnapshot hit, String content, String sourceTitle, Integer sourceVersion) {
}
