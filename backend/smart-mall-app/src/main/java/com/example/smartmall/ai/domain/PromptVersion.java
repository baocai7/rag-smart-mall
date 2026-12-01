package com.example.smartmall.ai.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

// 不可变提示词版本视图，包含正文摘要、变量模式与创建及审批信息。
// 字段 id：数据库主键，区别于对外公开编号。
// 字段 templateId：所属提示词模板的数据库 ID。
// 字段 templateCode：提示词模板的稳定业务代码。
// 字段 versionNo：模板内递增的版本序号。
public record PromptVersion(long id, long templateId, String templateCode, int versionNo,
        // 消息或提示词正文，供对应业务读取；内容摘要，用于追踪正文版本；提示词变量模式的 JSON 定义；该记录当前业务状态，状态流转由服务层约束。
        String content, String contentHash, String variablesSchema, String status,
        // 创建该模板或版本的用户 ID；批准版本生效的用户 ID，草稿可为空；记录创建时间；提示词版本生效时间。
        long createdBy, Long approvedBy, LocalDateTime createdAt, LocalDateTime activatedAt) { }
