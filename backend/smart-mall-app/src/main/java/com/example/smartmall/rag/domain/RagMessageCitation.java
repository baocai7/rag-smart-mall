package com.example.smartmall.rag.domain;

// 历史消息展示所需的来源标题、版本、页码、引用原文和商品关联。
public record RagMessageCitation(
        // 数据库主键，区别于对外公开编号。
        long id,
        // 答案引用的展示序号。
        int ordinal,
        // 用于展示引用的来源标题。
        String sourceTitle,
        // 对应知识来源版本号。
        Integer sourceVersion,
        // 来源页码，非分页来源可为空。
        Integer pageNo,
        // 支撑回答的来源原文摘录。
        String quote,
        // 关联商品标识，未限定商品时允许为空。
        Long productId) {
}
