package com.example.smartmall.ai.infrastructure;

// 引入 *，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.*;
// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ResultSet，提供时间、集合、数值或传输等基础类型。
import java.sql.ResultSet;
// 引入 SQLException，提供时间、集合、数值或传输等基础类型。
import java.sql.SQLException;
// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 ArrayList，提供时间、集合、数值或传输等基础类型。
import java.util.ArrayList;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;
// 引入 JdbcTemplate，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.stereotype.Repository;
// 引入 Transactional，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.transaction.annotation.Transactional;

// 将数据库适配器注册为 Spring 仓储组件。
@Repository
// 以 JDBC 管理模型档案和提示词版本；创建草稿、版本激活及其审计使用事务保持一致。
public class JdbcPromptManagementRepository implements PromptManagementRepository {
    // 数据库访问入口，动态过滤值通过问号参数绑定。
    private final JdbcTemplate jdbc;

    // 保存注入的 JDBC 模板供权限、模型、提示词与审计读写使用。
    public JdbcPromptManagementRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 按数据库当前状态核验操作者是否仍通过有效 PLATFORM_ADMIN 角色拥有 config:manage 权限。
    public boolean mayManage(long actorId) {
        // 只有用户、角色及管理权限关联均满足条件时返回 true，失效用户或删除用户不放行。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='PLATFORM_ADMIN'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='config:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 按可选能力和状态过滤模型档案，未指定过滤项时返回该维度全部档案。
    public List<ModelProfile> findModelProfiles(String capability, String status) {
        // 建立模型档案基础 SELECT，后续只拼接固定 SQL 片段。
        StringBuilder sql = new StringBuilder("""
                SELECT id, profile_code, provider, capability, model_name, base_url_config_key,
                       embedding_dims, context_window, options_json, status, version
                FROM ai_model_profile WHERE 1=1
                """);
        // 按添加过滤条件的顺序收集绑定值，避免把输入拼进 SQL。
        List<Object> args = new ArrayList<>();
        // 提供能力过滤时附加固定条件，并将能力值加入绑定参数。
        if (capability != null) { sql.append(" AND capability = ?"); args.add(capability); }
        // 提供状态过滤时附加固定条件，并将状态值加入绑定参数。
        if (status != null) { sql.append(" AND status = ?"); args.add(status); }
        // 以档案编码和主键稳定排序，保证管理列表顺序可预测。
        sql.append(" ORDER BY profile_code, id");
        // 执行参数化模型查询，并将每行还原为模型档案。
        return jdbc.query(sql.toString(), (rs, row) -> new ModelProfile(rs.getLong("id"),
                // 读取模型档案业务编码、供应商及模型能力。
                rs.getString("profile_code"), rs.getString("provider"), rs.getString("capability"),
                // 读取模型名和基础地址配置键，不读取真实认证密钥。
                rs.getString("model_name"), rs.getString("base_url_config_key"),
                // 维度和窗口允许为空，避免 JDBC 将 SQL NULL 误作零。
                nullableInt(rs, "embedding_dims"), nullableInt(rs, "context_window"),
                // 读取扩展选项 JSON、状态和配置版本号。
                rs.getString("options_json"), rs.getString("status"), rs.getInt("version")),
                // 按构造顺序绑定所有可选过滤值。
                args.toArray());
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 列出模板概要，左连接当前 ACTIVE 版本以展示激活版本号，状态过滤可选。
    public List<PromptTemplateSummary> findTemplates(String status) {
        // 模板左连接 ACTIVE 版本，未激活模板仍会返回；可选状态过滤只作用于模板，并按模板编码稳定排序。
        String sql = """
                SELECT t.id, t.template_code, t.name, t.purpose, t.status, t.created_by,
                       av.version_no AS active_version_no
                FROM ai_prompt_template t
                LEFT JOIN ai_prompt_version av ON av.template_id = t.id AND av.status = 'ACTIVE'
                WHERE (? IS NULL OR t.status = ?)
                ORDER BY t.template_code, t.id
                """;
        // 把模板和可空激活版本号映射为列表概要。
        return jdbc.query(sql, (rs, row) -> new PromptTemplateSummary(rs.getLong("id"),
                // 读取模板稳定编码、展示名与使用目的。
                rs.getString("template_code"), rs.getString("name"), rs.getString("purpose"),
                // 保留模板状态、可空激活版本和创建者身份。
                rs.getString("status"), nullableInt(rs, "active_version_no"), rs.getLong("created_by")),
                // 同一状态参数分别用于是否启用过滤和具体比较；null 表示不过滤。
                status, status);
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 读取指定模板的版本历史，可按状态过滤，按版本序号和主键倒序返回。
    public List<PromptVersion> findVersions(String templateCode, String status) {
        // 按模板编码联查版本及模板，状态参数为空时不过滤；摘要转十六进制，版本号倒序便于先看最新版本。
        String sql = """
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE t.template_code = ? AND (? IS NULL OR v.status = ?)
                ORDER BY v.version_no DESC, v.id DESC
                """;
        // 绑定模板编码与可选状态，统一用版本行映射器读取正文和审批信息。
        return jdbc.query(sql, (rs, row) -> mapVersion(rs), templateCode, status, status);
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 按版本数据库主键精确查询，未找到时返回空 Optional。
    public Optional<PromptVersion> findVersion(long versionId) {
        // 联查版本及其模板编码，把内容摘要按十六进制读取，其他字段按版本快照映射。
        List<PromptVersion> rows = jdbc.query("""
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE v.id = ?
                """, (rs, row) -> mapVersion(rs), versionId);
        // 未命中返回空，有记录时返回首个版本对象。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional
    // 锁定模板后计算下一版本号并插入 DRAFT，创建审计和草稿在同一事务提交。
    public PromptVersion createDraft(long templateId, long versionId, int versionNo, String content,
            // 内容摘要，用于追踪正文版本；提示词变量模式的 JSON 定义。
            // 同时持久化正文摘要、变量模式、作者与业务时间，摘要和模式已由服务层校验。
            String contentHash, String variablesSchema, long actorId, LocalDateTime now,
            // 本次请求追踪号，用于关联流事件和审计。
            // traceId 关联本次审计，actorRole 保留调用时实际授权角色。
            String traceId, String actorRole) {
        // 对模板行加锁，使同一模板的草稿编号分配或激活操作串行化。
        jdbc.queryForObject("SELECT id FROM ai_prompt_template WHERE id = ? FOR UPDATE",
                // 绑定草稿所属模板主键并锁定其数据库行。
                Long.class, templateId);
        // 在持有模板锁时查询该模板当前最大版本号加一。
        Integer next = jdbc.queryForObject(
                // 无历史版本时从版本 1 开始，已有版本则递增。
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM ai_prompt_version WHERE template_id = ?",
                // 返回整数版本号，并绑定目标模板 ID。
                Integer.class, templateId);
        // 写入正文、二进制内容摘要和 JSON 变量模式，初始状态固定为 DRAFT。
        int changed = jdbc.update("""
                INSERT INTO ai_prompt_version
                    (id, template_id, version_no, content, content_hash, variables_schema,
                     status, created_by, created_at)
                VALUES (?, ?, ?, ?, UNHEX(?), CAST(? AS JSON), 'DRAFT', ?, ?)
                """, versionId, templateId, next == null ? versionNo : next, content, contentHash, variablesSchema,
                // 记录当前操作者为作者，并使用业务时间作为创建时间。
                actorId, now);
        // 只有恰好插入一行才认定草稿创建成功，否则报错并回滚。
        if (changed != 1) throw new IllegalStateException("Prompt draft was not created.");
        // 在同一事务记录草稿创建审计，初始状态不存在。
        audit(versionId, traceId, actorId, actorRole, "AI_PROMPT_DRAFT_CREATED", null,
                // 审计后的目标状态为 DRAFT，时间与草稿创建一致。
                "DRAFT", now);
        // 重新读取刚写入的完整版本；事务内读不到结果则报错。
        return findVersion(versionId).orElseThrow();
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional
    // 锁定目标版本，校验可激活状态和作者/审批人分离，再退休旧版本并激活目标。
    public PromptVersion activate(long versionId, long actorId, LocalDateTime now,
            // 本次请求追踪号，用于关联流事件和审计。
            // traceId 关联本次审计，actorRole 保留调用时实际授权角色。
            String traceId, String actorRole) {
        // 读取并锁住目标版本，防止同一版本并发改动。
        PromptVersion target = findVersionForUpdate(versionId);
        // 已经激活的目标直接幂等返回，不重复退休或写审批审计。
        if (target.status().equals("ACTIVE")) return target;
        // 仅 DRAFT 与 RETIRED 允许成为新的激活版本。
        if (!target.status().equals("DRAFT") && !target.status().equals("RETIRED")) {
            // 状态不允许激活时返回状态冲突。
            throw conflict("Only DRAFT or RETIRED prompts can be activated.");
        }
        // 提示词作者不能审批自己的版本，执行双人审核约束。
        if (target.createdBy() == actorId) {
            // 作者与审批人相同违反业务规则，拒绝激活。
            throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    // 错误明确指出需要另一位具备权限的管理员审批。
                    "The prompt author cannot approve their own version.");
        }
        // 对模板行加锁，使同一模板的草稿编号分配或激活操作串行化。
        jdbc.queryForObject("SELECT id FROM ai_prompt_template WHERE id = ? FOR UPDATE",
                // 按目标版本所属模板加行锁，串行化该模板的激活切换。
                Long.class, target.templateId());
        // 先将同一模板当前 ACTIVE 版本改为 RETIRED，切换在同一事务内完成。
        jdbc.update("UPDATE ai_prompt_version SET status = 'RETIRED' WHERE template_id = ? AND status = 'ACTIVE'",
                // 只退休目标模板下的旧激活版本。
                target.templateId());
        // 以目标仍为 DRAFT 或 RETIRED 作为更新前提，设置 ACTIVE、审批人和激活时间。
        if (jdbc.update("""
                UPDATE ai_prompt_version
                SET status = 'ACTIVE', approved_by = ?, activated_at = ?
                WHERE id = ? AND status IN ('DRAFT', 'RETIRED')
                """, actorId, now, versionId) != 1) {
            // 目标状态并发改变导致更新不到一行时回滚整个激活事务。
            throw conflict("Prompt version changed concurrently.");
        }
        // 版本切换成功后写激活审计，保留操作者、角色与请求追踪。
        audit(versionId, traceId, actorId, actorRole, "AI_PROMPT_VERSION_ACTIVATED",
                // 审计记录切换前状态、ACTIVE 终态和发生时间。
                target.status(), "ACTIVE", now);
        // 重新读取刚写入的完整版本；事务内读不到结果则报错。
        return findVersion(versionId).orElseThrow();
    }

    // 按版本主键查询并加锁，供激活事务保护目标版本的状态检查。
    private PromptVersion findVersionForUpdate(long id) {
        // 联查版本及其模板编码，把内容摘要按十六进制读取，其他字段按版本快照映射。
        List<PromptVersion> rows = jdbc.query("""
                SELECT v.id, v.template_id, t.template_code, v.version_no, v.content,
                       HEX(v.content_hash) AS content_hash, v.variables_schema, v.status,
                       v.created_by, v.approved_by, v.created_at, v.activated_at
                FROM ai_prompt_version v JOIN ai_prompt_template t ON t.id = v.template_id
                WHERE v.id = ? FOR UPDATE
                """, (rs, row) -> mapVersion(rs), id);
        // 不存在的版本以资源不存在错误返回，避免继续激活。
        if (rows.isEmpty()) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                // 对外只说明目标版本不存在。
                "Prompt version was not found.");
        // 返回已加行锁的唯一版本供后续业务检查。
        return rows.getFirst();
    }

    // 为提示词版本操作插入成功审计，正文不写入审计，只保存状态变化。
    private void audit(long targetId, String traceId, long actorId, String role, String action,
            // before 允许为空以表达新建；after 与 now 描述本次操作结果。
            String before, String after, LocalDateTime now) {
        // 把操作写入审计表，生成独立审计主键，记录追踪、操作者、角色与目标版本。
        jdbc.update("""
                INSERT INTO sys_audit_log
                    (id, trace_id, actor_user_id, actor_role_code, action_code, target_type,
                     target_id, result_code, before_json, after_json, created_at)
                VALUES (?, ?, ?, ?, ?, 'AI_PROMPT_VERSION', ?, 'SUCCESS',
                        CASE WHEN ? IS NULL THEN NULL ELSE JSON_OBJECT('status', ?) END,
                        JSON_OBJECT('status', ?), ?)
                """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), traceId, actorId,
                // 目标 ID 用无符号字符串存储；旧状态为空时 before_json 为 SQL NULL，否则构造状态 JSON。
                role, action, Long.toUnsignedString(targetId), before, before, after, now);
    }

    // 把数据库版本行映射为领域快照，审批人与激活时间保留可空语义。
    private PromptVersion mapVersion(ResultSet rs) throws SQLException {
        // 读取版本主键与所属模板主键。
        return new PromptVersion(rs.getLong("id"), rs.getLong("template_id"),
                // 读取模板编码、版本号和提示词正文。
                rs.getString("template_code"), rs.getInt("version_no"), rs.getString("content"),
                // 保留十六进制内容摘要、变量模式 JSON 字符串与版本状态。
                rs.getString("content_hash"), rs.getString("variables_schema"), rs.getString("status"),
                // 作者必有值，审批者在草稿阶段可为空。
                rs.getLong("created_by"), nullableLong(rs, "approved_by"),
                // 统一转换创建和可空激活时间。
                time(rs, "created_at"), time(rs, "activated_at"));
    }

    // 读取可空整数列，避免 SQL NULL 被 JDBC getInt 转成零后丢失语义。
    private Integer nullableInt(ResultSet rs, String column) throws SQLException {
        // 读取整数后立即用 wasNull 区分真正的零与数据库空值。
        int value = rs.getInt(column); return rs.wasNull() ? null : value;
    }
    // 读取可空 long 列，例如尚未审批版本的 approved_by。
    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        // 读取 long 后立即检查 wasNull，保留空审批人。
        long value = rs.getLong(column); return rs.wasNull() ? null : value;
    }
    // 把可空数据库时间戳转换为 Java 业务时间。
    private LocalDateTime time(ResultSet rs, String column) throws SQLException {
        // SQL NULL 保持为空，其余时间戳转为 LocalDateTime。
        var value = rs.getTimestamp(column); return value == null ? null : value.toLocalDateTime();
    }
    // 统一构造状态冲突错误，供不可激活状态和并发修改分支使用。
    private ApiException conflict(String message) {
        // 使用 STATE_CONFLICT 保留具体冲突原因供上层响应。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
