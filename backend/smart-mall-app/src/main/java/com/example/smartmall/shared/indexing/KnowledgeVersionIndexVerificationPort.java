// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

/** Read-only publication gate against the current knowledge read alias. */
// 声明对指定知识版本索引执行校验的共享接口。
public interface KnowledgeVersionIndexVerificationPort {
    // 核验指定知识版本的索引事实，实际查询由实现方负责。
    boolean verify(String sourceId, String versionId, int indexVersion, List<KnowledgeChunkProvenance> chunks);
}
