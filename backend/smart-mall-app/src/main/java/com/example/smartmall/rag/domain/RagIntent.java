package com.example.smartmall.rag.domain;

/** Stable route codes used by the RAG orchestrator and trace records. */
// 稳定的 RAG 路由意图代码，用于编排与追踪记录。
public enum RagIntent {
    // 知识问答，需要检索可引用的证据。
    KNOWLEDGE,
    // 商品搜索类意图。
    SEARCH,
    // 价格或库存等实时商品事实意图。
    REALTIME_PRODUCT,
    // 订单相关意图，可能要求登录与实时工具。
    ORDER,
    // 配送相关实时业务意图。
    DELIVERY,
    // 同时涉及多类知识与实时业务。
    MIXED,
    // 请求人工服务的意图。
    HUMAN
}
