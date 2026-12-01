// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

/** Framework-neutral port used by knowledge workers to submit verified index documents. */
// 声明写入并核验知识索引的跨模块契约。
public interface KnowledgeIndexWritePort {

    // 按请求写入知识索引并返回核验结果；具体存储实现由适配器提供。
    KnowledgeIndexWriteResult writeAndVerifyKnowledge(List<KnowledgeIndexWriteRequest> documents);
}
