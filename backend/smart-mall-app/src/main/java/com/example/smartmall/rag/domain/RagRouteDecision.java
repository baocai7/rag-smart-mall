package com.example.smartmall.rag.domain;

/** Pure routing output; it authorizes no tool call and performs no external I/O. */
// 意图路由的纯决策结果，仅描述风险与前提，本身不执行工具或外部 I/O。
public record RagRouteDecision(
        // 路由识别的业务意图。
        RagIntent intent,
        // 该路由需要的风险级别。
        RagRiskLevel risk,
        // 关联商品标识，未限定商品时允许为空。
        String productId,
        // 后续业务是否要求登录身份。
        boolean requiresAuthentication,
        // 是否必须调用实时业务工具获取事实。
        boolean requiresRealtimeTool,
        // 路由规则是否允许继续处理。
        boolean allowed) {
}
