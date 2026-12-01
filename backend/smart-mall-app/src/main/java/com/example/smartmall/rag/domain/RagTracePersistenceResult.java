package com.example.smartmall.rag.domain;

/** Identifiers and counts returned after one atomic observability write. */
// 一次原子可观测性写入返回的追踪主键和命中、引用条数。
// 字段 traceId：本次请求追踪号，用于关联流事件和审计。
// 字段 tracePk：持久化追踪记录的数据库主键。
// 字段 hitCount：落库命中快照数。
// 字段 citationCount：本次保存的回答引用条数。
public record RagTracePersistenceResult(String traceId, long tracePk, int hitCount, int citationCount) {
}
