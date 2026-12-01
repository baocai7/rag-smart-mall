// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;

// 定义数据库内联保存的版本原文、标题及内容摘要的持久化访问契约。
public interface KnowledgeVersionInlineDocumentRepository {

    // 读取指定版本内联原文及其摘要，用于免对象存储解析。
    Optional<KnowledgeVersionInlineDocument> findInlineDocument(long versionId);
}
