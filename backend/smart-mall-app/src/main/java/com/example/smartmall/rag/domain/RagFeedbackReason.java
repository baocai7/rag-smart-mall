package com.example.smartmall.rag.domain;

// 受控反馈原因，便于统计回答质量问题。
public enum RagFeedbackReason {
    // 回答与问题不相关。
    NOT_RELEVANT,
    // 回答存在事实错误。
    FACTUAL_ERROR,
    // 回答使用的信息已过时。
    OUTDATED,
    // 实时工具结果或调用发生问题。
    TOOL_ERROR,
    // 用户认为回答存在不安全内容。
    UNSAFE,
    // 其他反馈原因，可结合评论说明。
    OTHER
}
