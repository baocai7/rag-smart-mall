// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 知识物理索引的完整版本写入与读回验证端口。
public interface KnowledgeIndexStore {
    // 声明或传递contract（索引契约）、snapshot（已验证目录或知识快照），保持调用参数与当前业务范围一致。
    void write(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot);
    // 声明或传递contract（索引契约）、snapshot（已验证目录或知识快照），保持调用参数与当前业务范围一致。
    void verify(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot);
}
