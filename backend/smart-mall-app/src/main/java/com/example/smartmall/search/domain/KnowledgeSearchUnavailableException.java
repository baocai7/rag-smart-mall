// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 知识搜索依赖不可用的固定异常，避免向上层透传底层请求内容和异常详情。
public class KnowledgeSearchUnavailableException extends RuntimeException {
    // 固定Java异常序列化版本，避免编译器为类结构推导不稳定版本号。
    private static final long serialVersionUID = 1L;

    // 构造固定异常，并保存允许公开的失败码，不透传底层依赖请求或异常正文。
    public KnowledgeSearchUnavailableException() {
        // 使用固定知识搜索不可用说明，不把底层依赖异常内容带到上层。
        super("Knowledge search is temporarily unavailable.");
    }
}
