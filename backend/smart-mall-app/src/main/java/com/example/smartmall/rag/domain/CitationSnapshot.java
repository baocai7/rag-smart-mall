package com.example.smartmall.rag.domain;

/** An answer citation snapshot. It intentionally stores no live document body. */
// 回答引用的历史来源快照，仅保存定位字段和受限摘录，不保存完整实时文档。
public record CitationSnapshot(
        // 知识来源标识。
        Long sourceId,
        // 当时使用的知识版本 ID。
        Long knowledgeVersionId,
        // 知识片段 ID，可回溯检索命中位置。
        Long chunkId,
        // 关联商品标识，未限定商品时允许为空。
        Long productId,
        // 答案引用的展示序号。
        int ordinal,
        // 来源页码，非分页来源可为空。
        Integer pageNo,
        // 回答生成时的来源标题快照。
        String sourceTitleSnapshot,
        // 回答生成时的来源版本快照。
        Integer sourceVersionSnapshot,
        // 回答生成时保存的受限原文摘录。
        String quoteSnapshot) {
}
