// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 知识检索读取端口，由ES适配器返回单路候选及命中数量。
public interface KnowledgeSearchStore {
    // 根据当前用例执行有界检索，并校验结果符合该模块的候选和分页约定。
    KnowledgeSearchPage search(KnowledgeSearchIndexContract contract, KnowledgeSearchQuery query);
}
