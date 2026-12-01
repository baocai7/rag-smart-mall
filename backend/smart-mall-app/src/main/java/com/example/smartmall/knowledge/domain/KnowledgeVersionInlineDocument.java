// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 数据库内联保存的版本原文、标题及内容摘要。
public record KnowledgeVersionInlineDocument(
        // 声明或接收 versionId：知识版本标识。
        long versionId,
        // 声明或接收 title：知识标题。
        String title,
        // 声明或接收 content：知识正文。
        String content,
        // 声明或接收 contentHash：内容摘要。
        byte[] contentHash) {
}
