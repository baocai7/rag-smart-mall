// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入SearchAnalyticsPage，用于搜索统计日志的不可变分页结果。
import com.example.smartmall.search.domain.SearchAnalyticsPage;
// 引入SearchAnalyticsQuery，用于按时间区间、查询指纹、结果类型及检索模式筛选搜索统计日志。
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
// 引入SearchAnalyticsRepository，用于搜索日志查询及当前管理权限核验的存储端口。
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
// 引入ApiException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ApiException;
// 引入ErrorCode，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ErrorCode;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入DateTimeParseException，表达UTC业务时间、日期范围或持续时间。
import java.time.format.DateTimeParseException;
// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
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
// 校验时间、查询指纹、结果类型和分页条件，验证当前管理权限后读取脱敏搜索日志。
public class SearchAnalyticsQueryService {
    // 默认从第1页读取。
    private static final int DEFAULT_PAGE = 1;
    // 缺省每页返回20条。
    private static final int DEFAULT_SIZE = 20;
    // 管理端页码上限，防止无界深分页。
    private static final int MAX_PAGE = 10_000;
    // 管理端每页条数上限。
    private static final int MAX_SIZE = 100;
    // 搜索统计支持的固定结果类型白名单。
    private static final Set<String> OUTCOMES = Set.of(
            "SUCCESS", "NO_RESULTS", "DEGRADED", "INDEX_STALE", "SEARCH_UNAVAILABLE");
    // 搜索统计允许筛选的实际检索模式。
    private static final Set<String> MODES = Set.of("BM25", "HYBRID", "BM25_FALLBACK");
    // 只接受版本化HMAC指纹，禁止用原始查询文本筛选脱敏日志。
    private static final String FINGERPRINT_PATTERN = "hmac:v1:[0-9a-f]{64}";

    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final SearchAnalyticsRepository repository;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;

    // 注入SearchAnalyticsQueryService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public SearchAnalyticsQueryService(SearchAnalyticsRepository repository, CurrentPrincipalProvider principals) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
        // 保存当前登录主体提供者，供该对象后续业务步骤使用。
        this.principals = principals;
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public SearchAnalyticsPage list(String from, String to, String queryFingerprint,
            // 声明或传递outcome（本次操作结果）、mode（实际检索模式）、page（页码或单路结果页）、size（每页条数），保持调用参数与当前业务范围一致。
            String outcome, String mode, String page, String size) {
        // 取得parsedFrom：解析可选ISO本地日期时间，格式错误时返回字段校验错误。
        LocalDateTime parsedFrom = parseTime(from, "from");
        // 取得parsedTo：解析可选ISO本地日期时间，格式错误时返回字段校验错误。
        LocalDateTime parsedTo = parseTime(to, "to");
        // 同时提供时间上下界时，起点不得晚于终点，避免无意义倒置区间。
        if (parsedFrom != null && parsedTo != null && parsedFrom.isAfter(parsedTo)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation("from must be earlier than or equal to to.");
        }
        // 取得契约或请求指纹：将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
        String fingerprint = blankToNull(queryFingerprint);
        // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
        if (fingerprint != null && !fingerprint.matches(FINGERPRINT_PATTERN)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation("queryFingerprint must be a versioned HMAC fingerprint.");
        }
        // 将按时间区间、查询指纹、结果类型及检索模式筛选搜索统计日志对象作为单路搜索或管理端筛选条件。
        var query = new SearchAnalyticsQuery(parsedFrom, parsedTo, fingerprint,
                // 将可选枚举输入规范化后按服务端白名单校验。
                parseEnum(outcome, OUTCOMES, "outcome"), parseEnum(mode, MODES, "mode"),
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Search analytics are currently unavailable.");
    }

    // 解析可选ISO本地日期时间，格式错误时返回字段校验错误。
    private LocalDateTime parseTime(String value, String field) {
        // 取得去除首尾空白后的输入：将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
        String normalized = blankToNull(value);
        // 去除首尾空白后的输入缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (normalized == null) {
            // 返回未设置值。
            return null;
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 返回本步骤结果：解析可选ISO本地日期时间，格式错误时返回字段校验错误。
            return LocalDateTime.parse(normalized);
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (DateTimeParseException exception) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be an ISO-8601 local date-time.");
        }
    }

    // 将可选枚举输入规范化后按服务端白名单校验。
    private String parseEnum(String value, Set<String> allowed, String field) {
        // 取得去除首尾空白后的输入：将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
        String normalized = blankToNull(value);
        // 去除首尾空白后的输入缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (normalized == null) {
            // 返回未设置值。
            return null;
        }
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        normalized = normalized.toUpperCase(Locale.ROOT);
        // 核验允许使用的枚举值集合、去除首尾空白后的输入之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!allowed.contains(normalized)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw validation(field + " must be a supported search analytics value.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }

    // 解析页码或条数，缺省时使用默认值，禁止小于1或超过上限。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 取得去除首尾空白后的输入：将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
        String normalized = blankToNull(value);
        // 去除首尾空白后的输入缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (normalized == null) {
            // 返回参数未填写时的默认值。
            return defaultValue;
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 把已通过格式检查的number转换成数值，同时由异常分支处理溢出。
            int number = Integer.parseInt(normalized);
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

    // 将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
    private String blankToNull(String value) {
        // 返回本步骤结果：将缺失或空白输入统一为未设置条件，其余输入去掉首尾空白。
        return value == null || value.isBlank() ? null : value.trim();
    }

    // 把字段格式或范围错误映射为统一的参数校验异常。
    private ApiException validation(String message) {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
