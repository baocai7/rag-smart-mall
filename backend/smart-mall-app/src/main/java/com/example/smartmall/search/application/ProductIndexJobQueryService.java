// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ProductIndexJobPage，用于管理端增量索引任务的分页数据与总数。
import com.example.smartmall.search.domain.ProductIndexJobPage;
// 引入ProductIndexJobQuery，用于管理端增量索引任务的商品、任务类型、状态、阶段及分页过滤条件。
import com.example.smartmall.search.domain.ProductIndexJobQuery;
// 引入ProductIndexJobRepository，用于增量索引任务的权限检查、分页/详情、重试状态、队列重排与审计存储端口。
import com.example.smartmall.search.domain.ProductIndexJobRepository;
// 引入ProductIndexJobRetryPolicy，用于人工重试规则：只允许失败任务和死亡事件在预算内重试。
import com.example.smartmall.search.domain.ProductIndexJobRetryPolicy;
// 引入ProductIndexJobRetryResult，用于人工重试受理后的任务标识、等待状态和下次重试时间。
import com.example.smartmall.search.domain.ProductIndexJobRetryResult;
// 引入ProductIndexJobRetryState，用于判断能否人工重试所需的任务状态、已重试次数、上限及outbox状态。
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
// 引入ProductIndexJobSummary，用于管理端展示的增量索引任务摘要，包含关联商品和事件、阶段进度、重试、目标版本与时间。
import com.example.smartmall.search.domain.ProductIndexJobSummary;
// 引入ApiException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ApiException;
// 引入ErrorCode，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ErrorCode;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入TraceContext，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceContext;
// 引入TraceIdGenerator，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入Clock，表达UTC业务时间、日期范围或持续时间。
import java.time.Clock;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入ZoneOffset，表达UTC业务时间、日期范围或持续时间。
import java.time.ZoneOffset;
// 引入ChronoUnit，表达UTC业务时间、日期范围或持续时间。
import java.time.temporal.ChronoUnit;
// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入Isolation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Isolation;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 向管理端提供增量索引任务分页、详情与人工重试；重试检查任务及outbox状态和预算，并与审计一起提交。
public class ProductIndexJobQueryService {

    // 默认从第1页读取。
    private static final int DEFAULT_PAGE = 1;
    // 缺省每页返回20条。
    private static final int DEFAULT_SIZE = 20;
    // 管理端页码上限，防止无界深分页。
    private static final int MAX_PAGE = 10_000;
    // 管理端每页条数上限。
    private static final int MAX_SIZE = 100;
    // 本入口仅管理商品上架投影和下架墓碑任务。
    private static final Set<String> JOB_TYPES = Set.of("PRODUCT_UPSERT", "PRODUCT_DELETE");
    // 可用于任务筛选的固定状态集合。
    private static final Set<String> STATUSES = Set.of(
            "PENDING", "RUNNING", "RETRY_WAIT", "SUCCEEDED", "FAILED", "CANCELLED");
    // 可用于任务筛选的固定处理阶段集合。
    private static final Set<String> STAGES = Set.of(
            "PENDING", "PARSE", "SPLIT", "EMBED", "WRITE_ES", "VERIFY", "SWITCH_ALIAS", "DONE");

    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductIndexJobRepository repository;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;
    // 保存追踪标识生成器，由当前对象后续步骤读取。
    private final TraceIdGenerator traces;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;

    // 注入ProductIndexJobQueryService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexJobQueryService(ProductIndexJobRepository repository, CurrentPrincipalProvider principals,
            // 声明或传递traces（追踪标识生成器）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            TraceIdGenerator traces, Clock clock) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
        // 保存当前登录主体提供者，供该对象后续业务步骤使用。
        this.principals = principals;
        // 保存追踪标识生成器，供该对象后续业务步骤使用。
        this.traces = traces;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock = clock;
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public ProductIndexJobPage list(String productId, String jobType, String status, String stage,
            // 声明或传递page（页码或单路结果页）、size（每页条数），保持调用参数与当前业务范围一致。
            String page, String size) {
        // 将管理端增量索引任务的商品、任务类型、状态、阶段及分页过滤条件对象作为单路搜索或管理端筛选条件。
        var query = new ProductIndexJobQuery(
                // 解析可选正数ID并检查持久化标识范围，未提供时不增加筛选条件。
                parseOptionalId(productId, "productId"),
                // 将可选枚举输入规范化后按服务端白名单校验。
                parseEnum(jobType, JOB_TYPES, "jobType"),
                // 将可选枚举输入规范化后按服务端白名单校验。
                parseEnum(status, STATUSES, "status"),
                // 将可选枚举输入规范化后按服务端白名单校验。
                parseEnum(stage, STAGES, "stage"),
                // 解析页码或条数，缺省时使用默认值，禁止小于1或超过上限。
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                // 解析页码或条数，缺省时使用默认值，禁止小于1或超过上限。
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor = authorize();
            // 取得当前业务处理结果：应用已验证筛选条件查询总数与当前页，并返回管理端分页模型。
            var result = repository.findPage(query);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回当前业务处理结果。
            return result;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 在当前权限与命名空间范围内读取任务详情。
    public ProductIndexJobSummary detail(String jobId) {
        // 取得业务标识：在可选ID解析基础上要求必须提供有效标识。
        long id = parseRequiredId(jobId, "jobId");
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor = authorize();
            // 取得detail：按任务ID读取单个增量索引任务详情。
            ProductIndexJobSummary detail = repository.findDetail(id);
            // detail缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if (detail == null) {
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product index job was not found.");
            }
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回detail。
            return detail;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 核验任务与关联事件满足重试规则后重新排队，权限复核与审计一起提交。
    public ProductIndexJobRetryResult retry(String jobId) {
        // 取得业务标识：在可选ID解析基础上要求必须提供有效标识。
        long id = parseRequiredId(jobId, "jobId");
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor = authorize();
            // 取得state：读取任务与关联事件的状态和重试计数，供重试策略判定。
            ProductIndexJobRetryState state = repository.findRetryState(id);
            // state缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if (state == null) {
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product index job was not found.");
            }
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if (!ProductIndexJobRetryPolicy.canRetry(
                    // 传递当前状态、关联事件状态、累计重试次数、最大重试次数，用于当前结果组装或下一步核验。
                    state.status(), state.outboxStatus(), state.retryCount(), state.maxRetry())) {
                // 当前状态或确认范围已变化，要求刷新后重新确认。
                throw conflict();
            }
            // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
            // 计算并保存人工重试计划时间，供当前步骤的后续校验或结果组装使用。
            LocalDateTime nextRetryAt = now.plus(ProductIndexJobRetryPolicy.delayBeforeRetry(state.retryCount()));
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (!repository.scheduleRetry(id, state.retryCount(), nextRetryAt)) {
                // 当前状态或确认范围已变化，要求刷新后重新确认。
                throw conflict();
            }
            // READ_COMMITTED observes a committed revocation after the locked queue changes.
            // 复查期间主体已变化时拒绝返回，避免使用不同用户的授权完成请求。
            if (authorize() != actor) {
                // 当前主体不再具备所需权限，停止操作。
                throw denied();
            }
            // 写入人工重试审计，只记录任务标识、重试次数和下次执行时间。
            repository.auditRetry(actor, TraceContext.currentTraceId().orElseGet(traces::next),
                    // 传递累计重试次数，用于当前结果组装或下一步核验。
                    id, state.retryCount() + 1, nextRetryAt);
            // 返回人工重试受理后的任务标识、等待状态和下次重试时间对象。
            return new ProductIndexJobRetryResult(id, "RETRY_WAIT", nextRetryAt);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor) {
        // 复查期间主体已变化时拒绝返回，避免使用不同用户的授权完成请求。
        if (authorize() != actor) {
            // 当前主体不再具备所需权限，停止操作。
            throw denied();
        }
    }

    // 从当前登录主体取出用户ID，并通过SQL重新核验当前操作权限。
    private long authorize() {
        // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 重新从SQL核验当前用户角色和权限，撤销后立即拒绝继续操作。
        if (!repository.mayManage(actor)) {
            // 当前主体不再具备所需权限，停止操作。
            throw denied();
        }
        // 返回当前操作用户标识。
        return actor;
    }

    // 构造固定的无权限错误，避免暴露底层权限表细节。
    private ApiException denied() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current product index task permission is required.");
    }

    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The product index job is not failed or has exhausted its retry budget.");
    }

    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Product index jobs are currently unavailable.");
    }

    // 解析可选正数ID并检查持久化标识范围，未提供时不增加筛选条件。
    private Long parseOptionalId(String value, String field) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) {
            // 返回未设置值。
            return null;
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 解析规范十进制ID，再检查是否落入数据库支持的正有符号long范围。
            long parsed = Long.parseUnsignedLong(value.trim());
            // Database IDs are signed BIGINT values. Reject unsigned values that
            // overflow into a negative long instead of allowing a lookup with a
            // value that cannot exist in the persisted identifier range.
            // 核验解析后的输入值之间的约束，条件不满足时按当前分支拒绝或处理。
            if (parsed <= 0) {
                // 把不符合允许范围的数值归入参数解析失败路径。
                throw new NumberFormatException("identifier is outside the supported range");
            }
            // 返回解析后的输入值。
            return parsed;
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (NumberFormatException exception) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be an unsigned integer within the supported ID range.");
        }
    }

    // 在可选ID解析基础上要求必须提供有效标识。
    private long parseRequiredId(String value, String field) {
        // 取得解析后的输入值：解析可选正数ID并检查持久化标识范围，未提供时不增加筛选条件。
        Long parsed = parseOptionalId(value, field);
        // 解析后的输入值缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (parsed == null) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " is required.");
        }
        // 返回解析后的输入值。
        return parsed;
    }

    // 将可选枚举输入规范化后按服务端白名单校验。
    private String parseEnum(String value, Set<String> allowed, String field) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) {
            // 返回未设置值。
            return null;
        }
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 核验允许使用的枚举值集合、去除首尾空白后的输入之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!allowed.contains(normalized)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be a valid product index job value.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }

    // 解析页码或条数，缺省时使用默认值，禁止小于1或超过上限。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isBlank()) {
            // 返回参数未填写时的默认值。
            return defaultValue;
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 把已通过格式检查的number转换成数值，同时由异常分支处理溢出。
            int number = Integer.parseInt(value.trim());
            // 核验该参数允许的上限之间的约束，条件不满足时按当前分支拒绝或处理。
            if (number < 1 || number > maximum) {
                // 把不符合允许范围的数值归入参数解析失败路径。
                throw new NumberFormatException();
            }
            // 返回number。
            return number;
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (NumberFormatException exception) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    // 把字段格式或范围错误映射为统一的参数校验异常。
    private ApiException validation(String message) {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
