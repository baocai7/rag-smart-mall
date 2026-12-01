package com.example.smartmall.rag.domain;

// 消息发送者类型，支撑会话展示及消息归属判断。
public enum ChatSenderType {
    // 用户发送的消息。
    USER,
    // AI 助手生成的消息。
    ASSISTANT,
    // 人工客服发送的消息。
    AGENT,
    // 系统内部提示或通知消息。
    SYSTEM
}
