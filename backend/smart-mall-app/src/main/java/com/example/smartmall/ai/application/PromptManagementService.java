package com.example.smartmall.ai.application;

// 引入 IdWorker，提供时间、集合、数值或传输等基础类型。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 *，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.*;
// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JsonNode，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets，提供时间、集合、数值或传输等基础类型。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，提供时间、集合、数值或传输等基础类型。
import java.security.MessageDigest;
// 引入 Clock，提供时间、集合、数值或传输等基础类型。
import java.time.Clock;
// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 ZoneOffset，提供时间、集合、数值或传输等基础类型。
import java.time.ZoneOffset;
// 引入 HexFormat，提供时间、集合、数值或传输等基础类型。
import java.util.HexFormat;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Locale，提供时间、集合、数值或传输等基础类型。
import java.util.Locale;
// 引入 DataAccessException，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.dao.DataAccessException;
// 引入 Service，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.stereotype.Service;
// 引入 TransactionException，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.transaction.TransactionException;
// 引入 Isolation，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.transaction.annotation.Transactional;

// 由 Spring 管理此业务服务，供控制器或其他服务注入。
@Service
// 管理模型档案与提示词版本；操作前后复核实时权限，草稿生成摘要，激活由仓储执行审批约束。
public class PromptManagementService {
    // 负责当前权限查询、模型档案与提示词版本持久化。
    private final PromptManagementRepository repository;
    // 把变量模式 JSON 对象编码为存储字符串。
    private final ObjectMapper mapper;
    // 注入时钟以统一 UTC 审计时间，并支持确定性的测试。
    private final Clock clock;
    // 当前上下文没有追踪号时生成新的审计追踪号。
    private final TraceIdGenerator traces;
    // 每次复核都读取当前认证身份，防止操作中身份发生变化。
    private final CurrentPrincipalProvider principals;

    // 注入仓储、JSON、时钟、追踪号和当前身份提供器。
    public PromptManagementService(PromptManagementRepository repository, ObjectMapper mapper,
            Clock clock, TraceIdGenerator traces, CurrentPrincipalProvider principals) {
        // 保存所有业务依赖，供读写和审计调用。
        this.repository = repository; this.mapper = mapper; this.clock = clock; this.traces = traces;
        // 保存可实时读取认证身份的依赖。
        this.principals = principals;
    }
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 按能力与状态读取模型档案，查询前后均检查数据库当前授权。
    public List<ModelProfile> models(String capability, String status) {
        // 能力过滤仅允许 CHAT 或 EMBEDDING，空值表示不过滤。
        String profileCapability = normalize(capability, "capability", "CHAT", "EMBEDDING");
        // 模型状态只允许 ACTIVE 或 DISABLED。
        String profileStatus = normalize(status, "status", "ACTIVE", "DISABLED");
        try {
            // 查询前确认登录身份和数据库实时管理权限。
            long actor = authorize();
            // 读取匹配过滤条件的模型公开配置档案。
            List<ModelProfile> result = repository.findModelProfiles(profileCapability, profileStatus);
            // 返回前再次确认权限与身份未变化，撤权后不泄露已读结果。
            recheck(actor);
            // 仅在末次授权复核通过后返回查询或写入结果。
            return result;
        // 数据库或事务依赖失败统一转为依赖不可用，不泄露连接池等内部细节。
        } catch (DataAccessException | TransactionException e) {
            // 返回稳定的提示词管理依赖不可用异常。
            throw unavailable();
        }
    }
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取模板概览，允许按启用或禁用状态过滤。
    public List<PromptTemplateSummary> templates(String status) {
        // 模板状态只允许 ENABLED 或 DISABLED。
        String templateStatus = normalize(status, "status", "ENABLED", "DISABLED");
        try {
            // 查询前确认登录身份和数据库实时管理权限。
            long actor = authorize();
            // 按校验后的状态查询模板及生效版本概览。
            List<PromptTemplateSummary> result = repository.findTemplates(templateStatus);
            // 返回前再次确认权限与身份未变化，撤权后不泄露已读结果。
            recheck(actor);
            // 仅在末次授权复核通过后返回查询或写入结果。
            return result;
        // 数据库或事务依赖失败统一转为依赖不可用，不泄露连接池等内部细节。
        } catch (DataAccessException | TransactionException e) {
            // 返回稳定的提示词管理依赖不可用异常。
            throw unavailable();
        }
    }
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 按规范化模板代码查询版本，支持草稿、生效或已退役状态。
    public List<PromptVersion> versions(String code, String status) {
        // 校验模板代码非空且最多 64 字符，再以 Locale.ROOT 统一成大写。
        String template = text(code, "templateCode", 64).toUpperCase(Locale.ROOT);
        // 版本状态只允许 DRAFT、ACTIVE 或 RETIRED。
        String versionStatus = normalize(status, "status", "DRAFT", "ACTIVE", "RETIRED");
        try {
            // 查询前确认登录身份和数据库实时管理权限。
            long actor = authorize();
            // 从仓储加载指定模板和状态下的版本。
            List<PromptVersion> result = repository.findVersions(template, versionStatus);
            // 返回前再次确认权限与身份未变化，撤权后不泄露已读结果。
            recheck(actor);
            // 仅在末次授权复核通过后返回查询或写入结果。
            return result;
        // 数据库或事务依赖失败统一转为依赖不可用，不泄露连接池等内部细节。
        } catch (DataAccessException | TransactionException e) {
            // 返回稳定的提示词管理依赖不可用异常。
            throw unavailable();
        }
    }
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 创建新草稿：校验正文和变量模式，固定摘要并记录操作者与追踪信息。
    public PromptVersion createDraft(String code, String content, JsonNode variables, CurrentPrincipal actor) {
        // 检查显式传入操作者有效，随后还要与当前认证身份核对。
        requireActor(actor);
        // 校验模板代码非空且最多 64 字符，再以 Locale.ROOT 统一成大写。
        String template = text(code, "templateCode", 64).toUpperCase(Locale.ROOT);
        // 规范化正文两端空白，并限制内容在十万字符内。
        String body = text(content, "content", 100_000);
        // 变量模式必须是 JSON 对象，数组或其他标量不可作为模式。
        if (variables == null || !variables.isObject()) throw invalid("variablesSchema must be a JSON object.");
        // 保存 JSON 序列化后的变量模式，用于持久化。
        String schema;
        // 将已验证的变量对象编码为 JSON 字符串。
        try { schema = mapper.writeValueAsString(variables); }
        // JSON 编码失败视作输入无效，不把原始编码异常带到响应。
        catch (Exception ex) { throw invalid("variablesSchema is invalid JSON."); }
        try {
            // 读取当前认证用户并核验其数据库实时配置管理授权。
            long authorized = authorize();
            // 显式操作者必须与当前认证用户一致，不能替他人创建或审批。
            if (authorized != actor.userId()) {
                // 身份或当前授权不符合要求时直接拒绝。
                throw denied();
            }
            // 获取模板后用规范化代码精确匹配目标模板。
            var templates = repository.findTemplates(null).stream()
                    // 模板代码精确相等，防止写入其他提示词模板。
                    .filter(item -> item.templateCode().equals(template)).toList();
            // 模板不存在时也先复核当前授权，避免撤权后泄露资源存在性。
            if (templates.isEmpty()) {
                // 操作结束前复查身份和权限；复查失败会使事务失败。
                recheck(authorized);
                // 当前身份仍有权限时，才返回模板不存在的业务错误。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Prompt template was not found.");
            }
            // 计算当前最大版本号加一；仓储仍会在模板锁内重新确定版本号。
            int next = repository.findVersions(template, null).stream().mapToInt(PromptVersion::versionNo)
                    .max().orElse(0) + 1;
            // 对规范化正文的 UTF-8 字节计算 SHA-256，并编码成十六进制摘要。
            String hash = HexFormat.of().formatHex(sha256(body.getBytes(StandardCharsets.UTF_8)));
            // 生成独立版本 ID，将正文、摘要、变量模式及审计上下文交给仓储写草稿。
            PromptVersion result = repository.createDraft(templates.getFirst().id(), IdWorker.getId(), next, body, hash,
                    schema, actor.userId(), now(), trace(), role(actor));
            // 操作结束前复查身份和权限；复查失败会使事务失败。
            recheck(authorized);
            // 仅在末次授权复核通过后返回查询或写入结果。
            return result;
        // 数据库或事务依赖失败统一转为依赖不可用，不泄露连接池等内部细节。
        } catch (DataAccessException | TransactionException e) {
            // 返回稳定的提示词管理依赖不可用异常。
            throw unavailable();
        }
    }
    // 声明本方法的事务边界；只读、传播级别和超时由此注解明确约束。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 解析目标版本号，使用当前身份审批版本，并在完成后复核实时权限。
    public PromptVersion activate(String versionId, CurrentPrincipal actor) {
        // 检查显式传入操作者有效，随后还要与当前认证身份核对。
        requireActor(actor);
        // 把前端字符串版本 ID 转为合法正整数。
        long id = id(versionId, "versionId");
        try {
            // 读取当前认证用户并核验其数据库实时配置管理授权。
            long authorized = authorize();
            // 显式操作者必须与当前认证用户一致，不能替他人创建或审批。
            if (authorized != actor.userId()) {
                // 身份或当前授权不符合要求时直接拒绝。
                throw denied();
            }
            // 暂存激活结果，待末次权限复核后返回。
            PromptVersion result;
            try {
                // 由仓储锁定版本并切换生效状态，同时记录审批人与追踪信息。
                result = repository.activate(id, actor.userId(), now(), trace(), role(actor));
            // 对版本不存在的错误单独补做权限复核，避免通过错误探测资源存在性。
            } catch (ApiException missing) {
                // 非资源不存在错误保持原业务语义直接传播。
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    // 权限检查通过时保留原始业务错误；其他业务错误也不重写。
                    throw missing;
                }
                // 操作结束前复查身份和权限；复查失败会使事务失败。
                recheck(authorized);
                // 权限检查通过时保留原始业务错误；其他业务错误也不重写。
                throw missing;
            }
            // 操作结束前复查身份和权限；复查失败会使事务失败。
            recheck(authorized);
            // 仅在末次授权复核通过后返回查询或写入结果。
            return result;
        // 数据库或事务依赖失败统一转为依赖不可用，不泄露连接池等内部细节。
        } catch (DataAccessException | TransactionException e) {
            // 返回稳定的提示词管理依赖不可用异常。
            throw unavailable();
        }
    }
    // 对给定字节计算 SHA-256，算法缺失视为运行环境故障。
    private byte[] sha256(byte[] value) { try { return MessageDigest.getInstance("SHA-256").digest(value); }
        // SHA-256 无法获取时不能继续创建无法核验摘要的草稿。
        catch (Exception ex) { throw new IllegalStateException("SHA-256 unavailable", ex); } }
    // 使用注入时钟转换为 UTC 数据库时间，避免依赖机器默认时区。
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }
    // 优先复用请求追踪号，没有上下文时生成新号供审计关联。
    private String trace() { return TraceContext.currentTraceId().orElseGet(traces::next); }
    // 从操作者角色集中按字典序选稳定角色，缺省使用 UNKNOWN 供审计。
    private String role(CurrentPrincipal actor) { return actor.roles().stream().sorted().findFirst().orElse("UNKNOWN"); }
    // 显式操作者必须存在且用户 ID 为正，不能仅信任外部传参。
    private void requireActor(CurrentPrincipal actor) { if (actor == null || actor.userId() <= 0) throw invalid("A valid actor is required."); }
    // 对必填文本 strip 后检查非空与长度上限，再返回规范值。
    private String text(String value, String field, int max) { String result = value == null ? "" : value.strip(); if (result.isEmpty() || result.length() > max) throw invalid(field + " must contain 1 to " + max + " characters."); return result; }
    // 可选过滤值归一为大写并与允许集合比对，空白表示不过滤，未知值报输入错误。
    private String normalize(String value, String field, String... allowed) { if (value == null || value.isBlank()) return null; String v = value.strip().toUpperCase(Locale.ROOT); for (String a : allowed) if (a.equals(v)) return v; throw invalid(field + " has an unsupported value."); }
    // 解析无符号文本后要求结果为正 long，拒绝零、溢出或非整数值。
    private long id(String value, String field) { try { long id = Long.parseUnsignedLong(value == null ? "" : value.strip()); if (id <= 0) throw new NumberFormatException(); return id; } catch (NumberFormatException ex) { throw invalid(field + " must be a positive integer."); } }
    // 把输入问题统一为 VALIDATION_FAILED，供 HTTP 错误处理器映射。
    private ApiException invalid(String message) { return new ApiException(ErrorCode.VALIDATION_FAILED, message); }
    // 每次读取当前身份并核验数据库实时管理授权，返回本次确认的用户 ID。
    private long authorize() {
        // 只接受已认证且 ID 为正的当前用户，否则返回未认证错误。
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 查询当前数据库授权，已撤销管理权限的用户不得继续。
        if (!repository.mayManage(actor)) {
            // 身份或当前授权不符合要求时直接拒绝。
            throw denied();
        }
        // 返回已通过实时权限检查的用户身份，供操作后比对。
        return actor;
    }
    // 再执行同一授权流程，并要求当前身份仍为初次校验的 actor。
    private void recheck(long actor) {
        // 权限仍在但身份已切换也必须拒绝，避免跨身份泄露操作结果。
        if (authorize() != actor) {
            // 身份或当前授权不符合要求时直接拒绝。
            throw denied();
        }
    }
    // 构造稳定的配置管理访问拒绝错误。
    private ApiException denied() {
        // 拒绝缺少当前平台配置管理授权的操作。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform configuration permission is required.");
    }
    // 构造不包含内部数据库细节的依赖故障错误。
    private ApiException unavailable() {
        // 对外提示管理功能暂时不可用，不返回底层数据库错误。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Prompt management is currently unavailable.");
    }
}
