// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 List：集合、可选值及数据校验。
import java.util.List;

/** Exposes the MySQL-authoritative set of fully indexed ACTIVE versions to retrieval. */
// 定义知识检索前从 MySQL 读取已启用、已生效且片段登记完整的版本范围。
public interface KnowledgeRetrievalScopePort {
    // 只返回源已启用、版本已生效且索引片段登记完整的版本标识。
    List<String> findVerifiedActiveVersionIds(String sourceId, String productId, int limit);
}
