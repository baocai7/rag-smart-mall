package com.example.smartmall.rag.domain;

// 路由需要的风险与身份约束级别，供上层决策。
public enum RagRiskLevel {
    // 无需额外认证的低风险处理级别。
    LOW,
    // 需要已登录身份的业务处理级别。
    AUTHENTICATED,
    // 更严格的高风险路由级别，后续服务继续按规则控制。
    HIGH
}
