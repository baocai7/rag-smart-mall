// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

/** Make a verified physical index readable without replacing another index generation. */
// 声明确保知识检索读别名可用的跨模块契约。
public interface KnowledgeIndexReadAliasPort {
    // 保证知识检索读别名可使用；具体别名操作由实现方负责。
    int ensureReadable(String verifiedPhysicalIndex);
}
