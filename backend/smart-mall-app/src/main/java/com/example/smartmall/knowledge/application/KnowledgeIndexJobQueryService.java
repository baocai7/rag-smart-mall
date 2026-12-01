// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeIndexJobPage：封装KnowledgeIndexJob查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
// 引入 KnowledgeIndexJobQuery：承载KnowledgeIndexJob经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexJobRetryResult：重试请求受理后的任务状态和下次可执行时间。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult;
// 引入 KnowledgeIndexJobRetryState：决定任务是否可重试的状态与预算快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
// 引入 KnowledgeIndexRetryPolicy：只允许预算内的失败任务重试，计算从 30 秒起且受上限约束的指数退避。
import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 ChronoUnit：UTC 时间、时长和租约截止时间计算。
import java.time.temporal.ChronoUnit;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 规范化任务查询条件，基于当前权限提供分页、详情和带比较更新的人工重试。
public class KnowledgeIndexJobQueryService {

    // 未传页码时从第一页开始。
    private static final int DEFAULT_PAGE = 1;
    // 未传分页大小时使用固定默认条数。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免无界偏移查询。
    private static final int MAX_PAGE = 10_000;
    // 限制单页结果数量，避免过量读取或暴露正文。
    private static final int MAX_SIZE = 100;
    // 接口允许的业务状态集合。
    private static final Set<String> STATUSES = Set.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "PENDING", "RUNNING", "RETRY_WAIT", "SUCCEEDED", "FAILED", "CANCELLED");
    // 接口允许的索引任务阶段集合。
    private static final Set<String> STAGES = Set.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "PENDING", "PARSE", "SPLIT", "EMBED", "WRITE_ES", "VERIFY", "SWITCH_ALIAS", "DONE");

    // 声明或接收 repository：索引任务查询、领取与租约仓储。
    private final KnowledgeIndexJobRepository repository;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 声明或接收 traces：追踪标识生成器。
    private final TraceIdGenerator traces;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;

    // 构造KnowledgeIndexJobQueryService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobQueryService(KnowledgeIndexJobRepository repository, CurrentPrincipalProvider principals,
            // 声明或接收 traces：追踪标识生成器；clock：可替换的时间来源。
            TraceIdGenerator traces, Clock clock) {
        // 保存构造依赖：索引任务查询、领取与租约仓储。
        this.repository = repository;
        // 保存构造依赖：当前登录身份提供器。
        this.principals = principals;
        // 保存构造依赖：追踪标识生成器。
        this.traces = traces;
        // 保存构造依赖：可替换的时间来源。
        this.clock = clock;
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验版本、任务状态、流水线阶段和分页，权限检查通过后返回任务列表。
    public KnowledgeIndexJobPage list(String versionId, String status, String stage,
            // 声明或接收 page：页码；size：每页条数。
            String page, String size) {
        // 建立 query（查询条件）：KnowledgeIndexJobQuery 数据。
        var query = new KnowledgeIndexJobQuery(
                // 允许空筛选，其余值必须是支持范围内的正标识。
                parseOptionalId(versionId, "versionId"),
                // 规范化可选枚举筛选并核对允许集合。
                parseEnum(status, STATUSES, "status"),
                // 规范化可选枚举筛选并核对允许集合。
                parseEnum(stage, STAGES, "stage"),
                // 未传时使用默认值，已传时要求整数且落在分页边界内。
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                // 未传时使用默认值，已传时要求整数且落在分页边界内。
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：authorize()。
            long actor=authorize();
            // 计算并保存 result（本次处理结果）：根据业务可见性与可选条件查询总数和一页数据。
            var result=repository.findPage(query);
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 返回本次处理结果。
            return result;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException e) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取权限范围内的一条业务详情。
    public KnowledgeIndexJobSummary detail(String jobId) {
        // 计算并保存 id（记录标识）：parseRequiredId(jobId, "jobId")（索引任务标识）。
        long id = parseRequiredId(jobId, "jobId");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：authorize()。
            long actor=authorize();
            // 计算并保存 detail（查询详情）：按业务可见性读取指定索引任务详情。
            KnowledgeIndexJobSummary detail = repository.findDetail(id);
            // 根据查询详情判断是否进入本分支（detail == null)）。
            if (detail == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge index job was not found.");
            }
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 返回查询详情。
            return detail;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException e) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 检查当前权限和失败任务预算后安排一次带审计的人工重试。
    public KnowledgeIndexJobRetryResult retry(String jobId) {
        // 计算并保存 id（记录标识）：parseRequiredId(jobId, "jobId")（索引任务标识）。
        long id = parseRequiredId(jobId, "jobId");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：authorize()。
            long actor = authorize();
            // 计算并保存 state（当前持久化状态）：读取可用于重试判定的任务状态和预算。
            KnowledgeIndexJobRetryState state = repository.findRetryState(id);
            // 根据当前持久化状态判断是否进入本分支（state == null)）。
            if (state == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge index job was not found.");
            }
            // 条件 !KnowledgeIndexRetryPolicy.canRetry( 决定当前分支。
            if (!KnowledgeIndexRetryPolicy.canRetry(
                    // 传入当前持久化状态的业务状态，供当前对象映射或边界校验使用。
                    state.status(), state.retryCount(), state.maxRetry())) {
                // 当前状态、身份快照或并发版本不符合预期的冲突错误。
                throw conflict();
            }
            // 计算并保存 now（当前 UTC 时间）：LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)（可替换的时间来源）。
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
            // 计算并保存 nextRetryAt（允许下次重试的时间）：now.plus(KnowledgeIndexRetryPolicy.delayBeforeRetry(state.retryCount()))（当前 UTC 时间、当前持久化状态、已消耗的重试次数）。
            LocalDateTime nextRetryAt = now.plus(KnowledgeIndexRetryPolicy.delayBeforeRetry(state.retryCount()));
            // 核对已用重试次数和剩余预算。
            if (!repository.scheduleRetry(id, state.retryCount(), nextRetryAt)) {
                // 当前状态、身份快照或并发版本不符合预期的冲突错误。
                throw conflict();
            }
            // READ_COMMITTED observes a committed revocation after the locked queue changes.
            // 重新取得的当前身份必须等于本次原始操作身份。
            if (authorize() != actor) {
                // 识别或构造当前授权不满足的业务错误。
                throw denied();
            }
            // 记录人工重试的当前用户、重试次数和下次执行时间。
            repository.auditRetry(actor, TraceContext.currentTraceId().orElseGet(traces::next),
                    // 传入当前持久化状态的已消耗的重试次数，供当前对象映射或边界校验使用。
                    id, state.retryCount() + 1, nextRetryAt);
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 返回重试请求受理后的任务状态和下次可执行时间。
            return new KnowledgeIndexJobRetryResult(id, "RETRY_WAIT", nextRetryAt);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException e) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(long actor) {
        // 重新取得的当前身份必须等于本次原始操作身份；条件触发则识别或构造当前授权不满足的业务错误。
        if(authorize()!=actor)throw denied();
    }

    // 检查当前登录身份及数据库实时管理或发布权限。
    private long authorize() {
        // 计算并保存 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 根据索引任务查询、领取与租约仓储判断是否进入本分支（!repository.mayManage(actor))）。
        if (!repository.mayManage(actor)) {
            // 识别或构造当前授权不满足的业务错误。
            throw denied();
        }
        // 返回当前操作身份。
        return actor;
    }

    // 识别或构造当前授权不满足的业务错误。
    private ApiException denied() {
        // 当前数据库有效权限不足。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge index task permission is required.");
    }

    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict() {
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job or source is not retryable, or its retry budget is exhausted.");
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge index jobs are currently unavailable.");
    }

    // 允许空筛选，其余值必须是支持范围内的正标识。
    private Long parseOptionalId(String value, String field) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 parsed（解析结果）：Long.parseUnsignedLong(value.trim())（待校验值）。
            long parsed = Long.parseUnsignedLong(value.trim());
            // 根据解析结果判断是否进入本分支（parsed <= 0)）。
            if (parsed <= 0) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException("identifier is outside the supported range");
            }
            // 返回解析结果。
            return parsed;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation(field + " must be an unsigned integer within the supported ID range.");
        }
    }

    // 在可选标识解析基础上额外拒绝缺失值。
    private long parseRequiredId(String value, String field) {
        // 计算并保存 parsed（解析结果）：parseOptionalId(value, field)（待校验值、正在校验的请求字段名）。
        Long parsed = parseOptionalId(value, field);
        // 根据解析结果判断是否进入本分支（parsed == null)）。
        if (parsed == null) {
            // 请求参数校验失败的错误。
            throw validation(field + " is required.");
        }
        // 返回解析结果。
        return parsed;
    }

    // 规范化可选枚举筛选并核对允许集合。
    private String parseEnum(String value, Set<String> allowed, String field) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 计算并保存 normalized（规范化后的值）：value.trim().toUpperCase(Locale.ROOT)（待校验值）。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 根据规范化后的值判断是否进入本分支（!allowed.contains(normalized))）。
        if (!allowed.contains(normalized)) {
            // 请求参数校验失败的错误。
            throw validation(field + " must be a valid knowledge index job value.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 未传时使用默认值，已传时要求整数且落在分页边界内。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回未传参数时的默认值。
            return defaultValue;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 number（解析后的整数）：Integer.parseInt(value.trim())（待校验值）。
            int number = Integer.parseInt(value.trim());
            // 根据允许上限判断是否进入本分支（number < 1 || number > maximum)）。
            if (number < 1 || number > maximum) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException();
            }
            // 返回解析后的整数。
            return number;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    // 构造请求参数校验失败的错误。
    private ApiException validation(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
