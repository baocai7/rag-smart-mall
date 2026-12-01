// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** Independent chat/guide entry gates; the guest gate applies to both kinds. */
// 保存普通 AI 聊天、AI 导购及游客聊天的入口开关。
public record AssistantEntryFlags(boolean aiChat,boolean aiGuide,boolean guestAiChat) { }
