package com.example.smartmall.rag.domain;

// 聊天消息生命周期状态，区分排队、生成和各种终态。
public enum ChatMessageStatus {
    // 消息已建立，等待生成执行。
    PENDING,
    // 助手正在逐步生成回复。
    STREAMING,
    // 消息已成功完成，可作为完整历史内容。
    COMPLETED,
    // 生成失败的终态，后续不再按成功回复推进。
    FAILED,
    // 本次生成已取消的终态。
    CANCELLED
}
