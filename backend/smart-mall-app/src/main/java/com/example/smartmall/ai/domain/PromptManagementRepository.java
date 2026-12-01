package com.example.smartmall.ai.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;

// 管理端模型与提示词仓储端口，写入同时接收操作者及追踪信息供审计。
public interface PromptManagementRepository {
    // 查询数据库中的当前管理权限，不仅依赖请求进入时的角色缓存。
    boolean mayManage(long actorId);
    // 根据可选能力与状态筛选模型配置档案。
    List<ModelProfile> findModelProfiles(String capability, String status);
    // 根据可选模板状态读取模板及当前生效版本概览。
    List<PromptTemplateSummary> findTemplates(String status);
    // 按模板代码读取版本，状态为空时不过滤状态。
    List<PromptVersion> findVersions(String templateCode, String status);
    // 按数据库版本 ID 查找提示词版本。
    Optional<PromptVersion> findVersion(long versionId);
    // 创建不可变草稿正文及摘要，并使用操作者、角色、追踪号和时间记录审计。
    PromptVersion createDraft(long templateId, long versionId, int versionNo, String content,
            // 内容摘要，用于追踪正文版本；提示词变量模式的 JSON 定义。
            String contentHash, String variablesSchema, long actorId, LocalDateTime now,
            // 本次请求追踪号，用于关联流事件和审计。
            String traceId, String actorRole);
    // 审批指定版本生效；状态切换及作者审批限制由实现保证。
    PromptVersion activate(long versionId, long actorId, LocalDateTime now,
            // 本次请求追踪号，用于关联流事件和审计。
            String traceId, String actorRole);
}
