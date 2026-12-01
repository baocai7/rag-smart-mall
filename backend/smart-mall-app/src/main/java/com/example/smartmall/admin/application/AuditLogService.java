// 声明审计日志所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogPage：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogPage;
// 引入 AuditLogQuery：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogQuery;
// 引入 AuditLogRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 AuditExportRequest：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditExportRequest;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JsonProcessingException：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest：使用安全随机源、摘要算法及密码学异常。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：使用安全随机源、摘要算法及密码学异常。
import java.security.NoSuchAlgorithmException;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 InputStream：读写导出流并处理 I/O 失败。
import java.io.InputStream;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 DateTimeParseException：处理业务时间、时区及有效期。
import java.time.format.DateTimeParseException;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 LinkedHashMap：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashMap;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Locale：使用集合、可选值、编码及文本工具。
import java.util.Locale;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 FileObjectStorageService：文件对象存储模块提供的类型或工具。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 TransactionException：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 审计查询与导出：提供游标分页、导出申请、独立审核和一次性下载；查询及写入完成后复核原操作者权限。
public class AuditLogService {
    // 约定 DEFAULT_LIMIT：未指定条数时使用的默认值。
    private static final int DEFAULT_LIMIT = 50;
    // 约定 MAX_LIMIT：接口允许的最大分页条数。
    private static final int MAX_LIMIT = 100;
    // 约定 RESULTS：可筛选的审计执行结果。
    private static final Set<String> RESULTS = Set.of("SUCCESS", "FAILED", "DENIED");
    // 声明审计日志数据仓储依赖，由构造器注入后供业务使用。
    private final AuditLogRepository repository;
    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper mapper;
    // 声明标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator ids;
    // 声明文件对象存储服务依赖，由构造器注入后供业务使用。
    private final FileObjectStorageService fileStorage;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @org.springframework.beans.factory.annotation.Autowired
    // 通过构造器接收审计日志所需依赖，并保存供后续业务调用。
    public AuditLogService(AuditLogRepository repository, ObjectMapper mapper, TraceIdGenerator ids,
            // 接收文件对象存储服务、当前请求身份提供器，供本方法或记录组件使用。
            FileObjectStorageService fileStorage, CurrentPrincipalProvider principals) {
        // 保存审计日志数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.mapper = mapper;
        // 保存标识生成器依赖或配置，供实例方法复用。
        this.ids = ids;
        // 保存文件对象存储服务依赖或配置，供实例方法复用。
        this.fileStorage = fileStorage;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 通过构造器接收审计日志所需依赖，并保存供后续业务调用。
    public AuditLogService(AuditLogRepository repository, ObjectMapper mapper, TraceIdGenerator ids,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 委托完整构造器初始化，并显式提供此调用采用的默认参数。
        this(repository, mapper, ids, null, principals);
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取审计日志列表。
    public AuditLogPage list(String actorUserId, String actionCode, String targetType, String targetId,
            // 接收审计结果编码、请求链路标识、查询起点、查询终点、分页游标、读取条数上限，供本方法或记录组件使用。
            String resultCode, String traceId, String from, String to, String cursor, String limit) {
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        AuditLogQuery query = query(actorUserId, actionCode, targetType, targetId, resultCode,
                // 传入请求链路标识、查询起点、查询终点、分页游标、读取条数上限，按上方方法或记录构造器的参数顺序绑定。
                traceId, from, to, cursor, limit);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得find的结果，保存为审计日志记录列表供后续使用。
            List<AuditLogEntry> rows = repository.find(query);
            // 仓储额外查询一条记录；超过用户请求条数说明后续仍有下一页。
            boolean more = rows.size() > query.limit() - 1;
            // 去掉仅用于探测下一页的额外记录，返回实际页面内容。
            List<AuditLogEntry> items = more ? rows.subList(0, query.limit() - 1) : rows;
            // 取得审计日志对象，保存为页码供后续使用。
            var page = new AuditLogPage(items, more, more ? encode(items.getLast()) : null);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回页码。
            return page;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if (authorize() != actor) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (!repository.mayRead(actor)) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
        // 返回通过授权的操作者 ID。
        return actor;
    }

    // 导出相关操作结束前再次核对原操作者及实时权限。
    private void recheckExport(long actor) {
        // 若核实当前用户仍具备审计导出审批或下载权限的结果，进入此分支处理。
        if (authorizeExport() != actor) {
            // 构造审计导出权限不足的异常。
            throw deniedExport();
        }
    }

    // 核实当前用户仍具备审计导出审批或下载权限。
    private long authorizeExport() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (!repository.mayExport(actor)) {
            // 构造审计导出权限不足的异常。
            throw deniedExport();
        }
        // 返回通过授权的操作者 ID。
        return actor;
    }

    // 构造当前业务权限不足的 API 异常。
    private ApiException denied() {
        // 返回权限不足错误对应的异常对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current audit permission is required.");
    }

    // 构造审计导出权限不足的异常。
    private ApiException deniedExport() {
        // 返回权限不足错误对应的异常对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current audit export permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Audit logs are currently unavailable.");
    }

    // 构造并校验查询条件，限定筛选范围及读取上限。
    private AuditLogQuery query(String actorUserId, String actionCode, String targetType, String targetId,
            // 接收审计结果编码、请求链路标识、查询起点、查询终点、分页游标、读取条数上限，供本方法或记录组件使用。
            String resultCode, String traceId, String from, String to, String cursor, String limit) {
        // 取得空 ID 参数保留为空，有值时校验正整数范围的结果，保存为本次操作通过授权的用户 ID供后续使用。
        Long actor = optionalId(actorUserId, "actorUserId");
        // 取得将可选编码去空格后以稳定 Locale 转成大写的结果，保存为本次处理结果供后续使用。
        String result = normalize(resultCode);
        // 若本次处理结果有值并满足额外约束，进入此分支处理。
        if (result != null && !RESULTS.contains(result)) {
            // 构造输入参数校验失败错误。
            throw validation("resultCode must be SUCCESS, FAILED, or DENIED.");
        }
        // 取得将可选编码转成大写并限制长度的结果，保存为被验证的调用或审计动作供后续使用。
        String action = boundedUpper(actionCode, "actionCode", 64);
        // 取得将可选编码转成大写并限制长度的结果，保存为目标记录供后续使用。
        String target = boundedUpper(targetType, "targetType", 64);
        // 取得保留可选筛选文本原大小写并限制长度的结果，保存为原始目标记录参数供后续使用。
        String targetValue = boundedRaw(targetId, "targetId", 64);
        // 取得保留可选筛选文本原大小写并限制长度的结果，保存为链路标识条件供后续使用。
        String trace = boundedRaw(traceId, "traceId", 26);
        // 取得解析可选 ISO 本地日期时间的结果，保存为已解析的起始时间供后续使用。
        LocalDateTime start = date(from, "from");
        // 取得解析可选 ISO 本地日期时间的结果，保存为已解析的结束时间供后续使用。
        LocalDateTime end = date(to, "to");
        // 若已解析的起始时间有值并满足额外约束，立即返回或拒绝继续处理。
        if (start != null && end != null && start.isAfter(end)) throw validation("from must not be after to.");
        // 取得解析有默认值的正整数并检查上限的结果，保存为pageSize供后续使用。
        int pageSize = positive(limit, DEFAULT_LIMIT, MAX_LIMIT, "limit");
        // 取得解码并校验分页游标中的时间戳与正整数 ID的结果，保存为解码后的数据供后续使用。
        Cursor decoded = decode(cursor);
        // 构造并返回AuditLogQuery对象，字段按下方实参组织。
        return new AuditLogQuery(actor, action, target, targetValue,
                // 传入本次处理结果、链路标识条件、已解析的起始时间、已解析的结束时间、根据解码后的数据为空选择空值或解码后的数据中的记录创建时间，按上方方法或记录构造器的参数顺序绑定。
                result, trace, start, end, decoded == null ? null : decoded.createdAt(),
                // 传入根据解码后的数据为空选择空值或解码后的数据中的记录 ID、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                decoded == null ? null : decoded.id(), pageSize + 1);
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验导出理由、确认语及范围，写入待审核导出申请。
    public ExportRequestResult requestExport(long actorId, Set<String> roles, String reason,
            // 接收导出确认文本，供本方法或记录组件使用。
            String confirmationText,
            // 接收操作者用户 ID、审计动作编码、审计目标类型、审计目标 ID，供本方法或记录组件使用。
            String actorUserId, String actionCode, String targetType, String targetId,
            // 接收审计结果编码、请求链路标识、查询起点、查询终点，供本方法或记录组件使用。
            String resultCode, String traceId, String from, String to) {
        // 取得去除首尾空白后的文本，保存为去除首尾空格后的原因供后续使用。
        String cleanReason = reason == null ? "" : reason.trim();
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (cleanReason.length() < 20 || cleanReason.length() > 500) {
            // 构造输入参数校验失败错误。
            throw validation("reason must contain between 20 and 500 characters.");
        }
        // 若确认语与约定的导出确认文本不一致，进入此分支处理。
        if (!"EXPORT AUDIT LOGS".equals(confirmationText)) {
            // 构造输入参数校验失败错误。
            throw validation("confirmationText must exactly match EXPORT AUDIT LOGS.");
        }
        // 传入构造并校验查询条件，限定筛选范围及读取上限的结果，对应上方调用或结果构造中的参数。
        query(actorUserId, actionCode, targetType, targetId, resultCode, traceId, from, to, null, "1");
        // 取得保留插入顺序的映射，保存为导出筛选条件供后续使用。
        Map<String, Object> filters = new LinkedHashMap<>();
        // 传入写入权限快照及其缓存有效期的结果，对应上方调用或结果构造中的参数。
        put(filters, "actorUserId", actorUserId); put(filters, "actionCode", actionCode);
        // 传入写入权限快照及其缓存有效期的结果，对应上方调用或结果构造中的参数。
        put(filters, "targetType", targetType); put(filters, "targetId", targetId);
        // 传入写入权限快照及其缓存有效期的结果，对应上方调用或结果构造中的参数。
        put(filters, "resultCode", resultCode); put(filters, "traceId", traceId);
        // 传入写入权限快照及其缓存有效期的结果，对应上方调用或结果构造中的参数。
        put(filters, "from", from); put(filters, "to", to);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，立即返回或拒绝继续处理。
            if (actor != actorId) throw denied();
            // 取得MyBatis-Plus 生成的唯一主键，保存为记录 ID供后续使用。
            long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
            // 取得角色集合经 contains 处理得到的业务值，保存为角色编码供后续使用。
            String role = roles.contains("PLATFORM_ADMIN") ? "PLATFORM_ADMIN"
                    // 条件不成立时采用按映射、过滤或排序规则处理后的集合。
                    : roles.stream().sorted().findFirst().orElse(null);
            // 取得TraceContext经 currentTraceId 处理得到的业务值，保存为requestTraceId供后续使用。
            String requestTraceId = TraceContext.currentTraceId().orElseGet(ids::next);
            // 取得保留插入顺序的映射，保存为导出范围及脱敏标记供后续使用。
            Map<String, Object> scope = new LinkedHashMap<>();
            // 向导出范围及脱敏标记建立键与业务值的对应关系。
            scope.put("filters", filters);
            // 向导出范围及脱敏标记建立键与业务值的对应关系。
            scope.put("reason", cleanReason);
            // 把本次导出范围标记为脱敏导出，保留在申请范围中供后台生成任务读取。
            scope.put("redacted", true);
            // 写入导出申请及其范围和确认凭据。
            repository.appendExportRequest(id, actor, role, requestTraceId, mapper.writeValueAsString(scope),
                    // 传入将申请 ID 与确认文本绑定后计算 SHA-256，供申请记录留证的结果，对应上方调用或结果构造中的参数。
                    confirmationHash(id, confirmationText));
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 构造并返回ExportRequest对象，字段按下方实参组织。
            return new ExportRequestResult(Long.toUnsignedString(id), "PENDING");
        // 处理文件读写或 JSON 编解码失败，按本分支约定报错或保留清理进度。
        } catch (JsonProcessingException ex) {
            // 以内部处理错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Export request could not be recorded.");
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取导出申请状态并在返回前复核实时权限。
    public AuditExportRequest exportRequest(String requestId) {
        // 取得空 ID 参数保留为空，有值时校验正整数范围的结果，保存为转换后的数值供后续使用。
        Long parsed = optionalId(requestId, "requestId");
        // 若转换后的数值为空，立即返回或拒绝继续处理。
        if (parsed == null) throw validation("requestId is required.");
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得按申请 ID 查询导出审批与执行状态的结果，保存为审计导出申请请求 DTO供后续使用。
            AuditExportRequest request = repository.findExportRequest(parsed);
            // 若审计导出申请请求 DTO为空，进入此分支处理。
            if (request == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Audit export request was not found.");
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回审计导出申请请求 DTO。
            return request;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 禁止申请人自审，并以条件更新写入审批决定和审计记录。
    public ExportDecisionResult decideExport(String requestId, long reviewerId, boolean approve,
            // 接收申请或审批原因，供本方法或记录组件使用。
            String reason) {
        // 取得空 ID 参数保留为空，有值时校验正整数范围的结果，保存为转换后的数值供后续使用。
        Long parsed = optionalId(requestId, "requestId");
        // 若转换后的数值为空，立即返回或拒绝继续处理。
        if (parsed == null) throw validation("requestId is required.");
        // 取得去除首尾空白后的文本，保存为去除首尾空格后的原因供后续使用。
        String cleanReason = reason == null ? "" : reason.trim();
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            // 构造输入参数校验失败错误。
            throw validation("decision reason must contain between 5 and 500 characters.");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得核实当前用户仍具备审计导出审批或下载权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorizeExport();
            // 若身份与最初授权的操作者不一致，立即返回或拒绝继续处理。
            if (actor != reviewerId) throw deniedExport();
            // 取得按申请 ID 查询导出审批与执行状态的结果，保存为审计导出申请请求 DTO供后续使用。
            AuditExportRequest request = repository.findExportRequest(parsed);
            // 若审计导出申请请求 DTO为空，进入此分支处理。
            if (request == null) {
                // 导出相关操作结束前再次核对原操作者及实时权限。
                recheckExport(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Audit export request was not found.");
            }
            // 若申请人与审核人相同，违反独立审批要求，进入此分支处理。
            if (request.requestedBy() != null && request.requestedBy() == reviewerId) {
                // 以业务规则错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "The requester cannot approve their own audit export.");
            }
            // 取得TraceContext经 currentTraceId 处理得到的业务值，保存为请求链路标识供后续使用。
            String traceId = TraceContext.currentTraceId().orElseGet(ids::next);
            // 若禁止申请人自审，并以条件更新写入审批决定和审计记录的结果，进入此分支处理。
            if (!repository.decideExport(parsed, request.requestedBy() == null ? 0 : request.requestedBy(),
                    // 传入通过授权的操作者 ID、是否审核通过、根据去除首尾空格后的原因中的isBlank选择空值或去除首尾空格后的原因、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                    actor, approve, cleanReason.isBlank() ? null : cleanReason, traceId)) {
                // 以状态或版本冲突错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "Audit export request is no longer pending.");
            }
            // 导出相关操作结束前再次核对原操作者及实时权限。
            recheckExport(actor);
            // 构造并返回ExportDecision对象，字段按下方实参组织。
            return new ExportDecisionResult(Long.toUnsignedString(parsed), approve ? "APPROVED" : "REJECTED");
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 取得可下载文件流，原子标记已下载，并在返回前复核导出权限。
    public ExportDownload downloadExport(String requestId, long actorId) {
        // 取得空 ID 参数保留为空，有值时校验正整数范围的结果，保存为转换后的数值供后续使用。
        Long parsed = optionalId(requestId, "requestId");
        // 若转换后的数值为空，立即返回或拒绝继续处理。
        if (parsed == null) throw validation("requestId is required.");
        // 先将导出文件输入流设为空，后续仅在实际取得资源后才清理或使用。
        InputStream stream = null;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得核实当前用户仍具备审计导出审批或下载权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorizeExport();
            // 若身份与最初授权的操作者不一致，立即返回或拒绝继续处理。
            if (actor != actorId) throw deniedExport();
            // 取得读取尚未下载且未过期的导出文件信息的结果，保存为可下载文件描述供后续使用。
            AuditLogRepository.AuditExportDownload download = repository.findExportDownload(parsed);
            // 若可下载文件描述为空，进入此分支处理。
            if (download == null) {
                // 导出相关操作结束前再次核对原操作者及实时权限。
                recheckExport(actor);
                // 以状态或版本冲突错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "Audit export is unavailable, expired, or already downloaded.");
            }
            // 取得审批结果对应对象的输入流；后续资格检查失败时会关闭该流。
            stream = fileStorage.get(download.objectKey());
            // 取得TraceContext经 currentTraceId 处理得到的业务值，保存为请求链路标识供后续使用。
            String traceId = TraceContext.currentTraceId().orElseGet(ids::next);
            // 条件消耗一次性下载资格；若已被其他请求消耗则拒绝返回文件流。
            if (!repository.markDownloaded(parsed, actor, traceId)) {
                // 以状态或版本冲突错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                        "Audit export is unavailable, expired, or already downloaded.");
            }
            // 导出相关操作结束前再次核对原操作者及实时权限。
            recheckExport(actor);
            // 构造并返回ExportDownload对象，字段按下方实参组织。
            return new ExportDownload(stream, download.contentType(), download.originalName(), download.sizeBytes());
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 传入失败路径关闭已打开的下载流，避免资源泄漏的结果，对应上方调用或结果构造中的参数。
            closeQuietly(stream);
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
        } catch (RuntimeException ex) {
            // 传入失败路径关闭已打开的下载流，避免资源泄漏的结果，对应上方调用或结果构造中的参数。
            closeQuietly(stream);
            // 保持原异常向上抛出，避免把真实失败伪装成成功或其他错误。
            throw ex;
        }
    }

    // 失败路径关闭已打开的下载流，避免资源泄漏。
    private void closeQuietly(InputStream stream) {
        // 若导出文件输入流为空，立即返回或拒绝继续处理。
        if (stream == null) return;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try { stream.close(); } catch (java.io.IOException ignored) { }
    }

    // 将申请 ID 与确认文本绑定后计算 SHA-256，供申请记录留证。
    private String confirmationHash(long id, String confirmationText) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得SHA-256 摘要计算器，保存为文件或文本的字节数据供后续使用。
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    // 对前面构造的字节内容计算 SHA-256 摘要。
                    .digest((Long.toUnsignedString(id) + ":" + confirmationText.trim())
                            // 以 UTF-8 将文本编码为字节。
                            .getBytes(StandardCharsets.UTF_8));
            // 返回摘要字节的十六进制文本。
            return java.util.HexFormat.of().formatHex(bytes);
        // 运行环境缺少要求的摘要算法时立即报错，避免降级为不安全结果。
        } catch (NoSuchAlgorithmException ex) {
            // 以内部处理错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Export request could not be recorded.");
        }
    }

    // 把末条日志的时间与 ID 编码为 URL 安全分页游标。
    private String encode(AuditLogEntry item) {
        // 取得按当前业务参数计算或拼接得到的值，保存为当前待校验值供后续使用。
        String value = item.createdAt().toInstant(ZoneOffset.UTC).toEpochMilli() + ":" + Long.toUnsignedString(item.id());
        // 返回UTF-8 编码的文本字节。
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    // 解码并校验分页游标中的时间戳与正整数 ID。
    private Cursor decode(String value) {
        // 若当前待校验值为空或文本空白，立即返回或拒绝继续处理。
        if (value == null || value.isBlank()) return null;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得按指定字符集或码点范围构造的字符串，保存为解码后的数据供后续使用。
            String decoded = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
            // 取得按当前业务参数计算或拼接得到的值，保存为分页游标拆分后的字段供后续使用。
            String[] pieces = decoded.split(":", -1);
            // 若数据长度、数量或结构不符合当前约束，立即返回或拒绝继续处理。
            if (pieces.length != 2) throw new IllegalArgumentException();
            // 取得Long经 parseLong 处理得到的业务值，保存为游标中的 UTC 毫秒时间戳供后续使用。
            long millis = Long.parseLong(pieces[0]);
            // 取得Long经 parseUnsignedLong 处理得到的业务值，保存为记录 ID供后续使用。
            long id = Long.parseUnsignedLong(pieces[1]);
            // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
            if (millis < 0 || id <= 0) throw new IllegalArgumentException();
            // 构造并返回Cursor对象，字段按下方实参组织。
            return new Cursor(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneOffset.UTC), id);
        // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
        } catch (RuntimeException ex) {
            // 构造输入参数校验失败错误。
            throw validation("cursor is invalid.");
        }
    }
    // 空 ID 参数保留为空，有值时校验正整数范围。
    private Long optionalId(String v, String f) { if (v == null || v.isBlank()) return null; try { long n=Long.parseUnsignedLong(v.trim()); if(n<=0) throw new NumberFormatException(); return n; } catch(NumberFormatException e){ throw validation(f+" must be a positive integer."); } }
    // 将可选编码转成大写并限制长度。
    private String boundedUpper(String v, String f, int max) { String n=normalize(v); if(n!=null && n.length()>max) throw validation(f+" is too long."); return n; }
    // 保留可选筛选文本原大小写并限制长度。
    private String boundedRaw(String v, String f, int max) { String n=v==null||v.isBlank()?null:v.trim(); if(n!=null&&n.length()>max)throw validation(f+" is too long."); return n; }
    // 将可选编码去空格后以稳定 Locale 转成大写。
    private String normalize(String v) { return v == null || v.isBlank() ? null : v.trim().toUpperCase(Locale.ROOT); }
    // 解析可选 ISO 本地日期时间。
    private LocalDateTime date(String v, String f) { if(v==null||v.isBlank()) return null; try{return LocalDateTime.parse(v.trim());}catch(DateTimeParseException e){throw validation(f+" must be an ISO local date-time.");} }
    // 解析有默认值的正整数并检查上限。
    private int positive(String v,int d,int max,String f){ if(v==null||v.isBlank()) return d; try{int n=Integer.parseInt(v.trim()); if(n<1||n>max) throw new NumberFormatException(); return n;}catch(NumberFormatException e){throw validation(f+" must be between 1 and "+max+".");} }
    // 仅把有值且非空白的筛选条件加入导出范围映射。
    private void put(Map<String,Object> m,String k,String v){ if(v!=null&&!v.isBlank())m.put(k,v.trim()); }
    // 构造输入参数校验失败错误。
    private ApiException validation(String message){ return new ApiException(ErrorCode.VALIDATION_FAILED,message); }
    // 以不可变记录承载审计日志的 Cursor，供层间传递或形成快照。
    private record Cursor(LocalDateTime createdAt,long id){}
    // 以不可变记录承载审计日志的 ExportRequestResult，供层间传递或形成快照。
    public record ExportRequestResult(String requestId,String status){}
    // 以不可变记录承载审计日志的 ExportDecisionResult，供层间传递或形成快照。
    public record ExportDecisionResult(String requestId, String status) {}
    // 以不可变记录承载审计日志的 ExportDownload，供层间传递或形成快照。
    public record ExportDownload(InputStream stream, String contentType, String originalName, long sizeBytes) {}
}
