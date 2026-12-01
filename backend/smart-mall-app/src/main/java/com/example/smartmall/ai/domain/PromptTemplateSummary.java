package com.example.smartmall.ai.domain;

// 提示词模板概览，展示启用状态和当前生效版本号。
// 字段 id：数据库主键，区别于对外公开编号。
// 字段 templateCode：提示词模板的稳定业务代码。
// 字段 name：管理端展示名称。
public record PromptTemplateSummary(long id, String templateCode, String name,
        // 模板用途说明；该记录当前业务状态，状态流转由服务层约束；当前生效提示词版本号，没有生效版本时可为空；创建该模板或版本的用户 ID。
        String purpose, String status, Integer activeVersionNo, long createdBy) { }
