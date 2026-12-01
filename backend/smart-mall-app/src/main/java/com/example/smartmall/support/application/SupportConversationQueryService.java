// 声明 com.example.smartmall.support.application 包，归属应用服务层，组织业务流程。
package com.example.smartmall.support.application;

// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 SupportConversationPage，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入 SupportConversationQuery，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationQuery;
// 引入 SupportConversationRepository，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationRepository;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 DateTimeParseException，用于时间表示与可替换时钟。
import java.time.format.DateTimeParseException;
// 引入 Locale，用于集合、空值包装或通用工具。
import java.util.Locale;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Service，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Service;
// 引入 DataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.TransactionException;
// 引入 Isolation，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Transactional;

// 将当前业务服务注册为 Spring 组件。
@Service
// 校验并规范化会话筛选条件，在独立只读事务中查询队列，并在查询前后检查当前数据库权限。
public class SupportConversationQueryService {
    // 定义 INTENTS 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Set<String> INTENTS = Set.of("KNOWLEDGE", "SEARCH", "REALTIME_PRODUCT",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "ORDER", "DELIVERY", "MIXED", "HUMAN", "UNKNOWN");
    // 保存数据访问接口（SupportConversationRepository）；由构造器或依赖注入提供。
    private final SupportConversationRepository repository;
    // 保存当前身份提供器（CurrentPrincipalProvider）；由构造器或依赖注入提供。
    private final CurrentPrincipalProvider principals;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public SupportConversationQueryService(SupportConversationRepository repository,
            // 接收当前身份提供器参数（CurrentPrincipalProvider），供当前方法处理。
            CurrentPrincipalProvider principals) {
        // 保存数据访问接口，供当前对象后续方法使用。
        this.repository = repository;
        // 保存当前身份提供器，供当前对象后续方法使用。
        this.principals = principals;
    }

    // 配置当前操作的事务边界；只读、传播级别及隔离级别以注解参数为准。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 补充注解配置参数，具体隔离级别、超时或类型以本行声明为准。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 先校验所有筛选参数，再在独立只读事务中检查当前权限、查询分页、复查权限，避免查询期间撤权后返回内容。
    public SupportConversationPage list(String from, String to, String intent, String satisfaction,
            // 接收知识命中筛选参数（String），供当前方法处理。
            String knowledgeHit, String toolFailed, String status, String page, String size) {
        // 计算开始时间（LocalDateTime）：`time(from, "from")`。
        LocalDateTime start = time(from, "from"), end = time(to, "to");
        // 检查 `start != null && end != null && start.isAfter(end)`；条件满足时拒绝当前输入或状态。
        if (start != null && end != null && start.isAfter(end)) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw validation("from must not be after to.");
        }
        // 创建查询条件（var），初始化参数见当前表达式。
        var query=new SupportConversationQuery(start, end,
                // 把可选枚举筛选值去空白并统一大写，再与允许集合比较。
                code(intent, INTENTS, "intent"),
                // 把可选枚举筛选值去空白并统一大写，再与允许集合比较。
                code(satisfaction, Set.of("POSITIVE", "NEGATIVE", "UNRATED"), "satisfaction"),
                // 将 true/false 字符串转换为可空布尔值；未输入保留空值，非法输入返回参数错误。
                bool(knowledgeHit, "knowledgeHit"), bool(toolFailed, "toolFailed"),
                // 把可选枚举筛选值去空白并统一大写，再与允许集合比较。
                code(status, Set.of("ACTIVE", "CLOSED"), "status"),
                // 解析正整数分页参数；缺失时使用默认值，超出上界或格式错误时拒绝。
                number(page, 1, 10_000, "page"), number(size, 20, 100, "size"));
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 创建当前操作用户（long），初始化参数见当前表达式。
            long actor=principals.current().filter(p -> p.userId()>0).orElseThrow(() ->
                    // 通过 `new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId()` 完成当前依赖调用或数据转换。
                    new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
            // 检查当前数据库权限；具体参数见本行。
            authorize(actor);
            // 计算结果（SupportConversationPage）：`repository.findPage(query)`。
            SupportConversationPage result=repository.findPage(query);
            // 检查当前数据库权限；具体参数见本行。
            authorize(actor);
            // 返回 结果，作为当前方法的处理结果。
            return result;
        // 捕获 TransactionException exception，进入下方统一转换或资源处理逻辑。
        } catch (TransactionException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "Conversation queue is currently unavailable.");
        }
    }

    // 从数据库检查当前会话读取权限；数据库故障转为依赖不可用，权限撤销则拒绝返回。
    private void authorize(long actor) {
        // 声明是否具有权限（boolean），稍后根据实际执行结果赋值。
        final boolean allowed;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 把 `repository.canReadCurrent(actor)` 保存到是否具有权限。
            allowed=repository.canReadCurrent(actor);
        // 捕获 DataAccessException failure，进入下方统一转换或资源处理逻辑。
        } catch (DataAccessException failure) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "Conversation queue authorization is temporarily unavailable.");
        }
        // 检查 `!allowed`；条件满足时拒绝当前输入或状态。
        if (!allowed) throw new ApiException(ErrorCode.ACCESS_DENIED,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Current conversation queue permission is required.");
    }

    // 把空白输入转为空值，否则去除首尾空白。
    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    // 把可选枚举筛选值去空白并统一大写，再与允许集合比较。
    private String code(String value, Set<String> allowed, String field) {
        // 计算规范化值（String）：`clean(value)`。
        String normalized = clean(value);
        // 根据 规范化值未提供 决定是否执行此分支。
        if (normalized == null) return null;
        // 把 `normalized.toUpperCase(Locale.ROOT)` 保存到规范化值。
        normalized = normalized.toUpperCase(Locale.ROOT);
        // 检查 `!allowed.contains(normalized)`；条件满足时拒绝当前输入或状态。
        if (!allowed.contains(normalized)) throw validation(field + " is unsupported.");
        // 返回 规范化值，作为当前方法的处理结果。
        return normalized;
    }
    // 将 true/false 字符串转换为可空布尔值；未输入保留空值，非法输入返回参数错误。
    private Boolean bool(String value, String field) {
        // 计算规范化值（String）：`clean(value)`。
        String normalized = clean(value);
        // 根据 规范化值未提供 决定是否执行此分支。
        if (normalized == null) return null;
        // 根据 `normalized.equalsIgnoreCase("true")` 决定是否执行此分支。
        if (normalized.equalsIgnoreCase("true")) return true;
        // 检查 `normalized.equalsIgnoreCase("false")`；条件满足时拒绝当前输入或状态。
        if (normalized.equalsIgnoreCase("false")) return false;
        // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
        throw validation(field + " must be true or false.");
    }
    // 解析正整数分页参数；缺失时使用默认值，超出上界或格式错误时拒绝。
    private int number(String value, int fallback, int max, String field) {
        // 计算规范化值（String）：`clean(value)`。
        String normalized = clean(value);
        // 根据 规范化值未提供 决定是否执行此分支。
        if (normalized == null) return fallback;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算数值（int）：`Integer.parseInt(normalized)`。
            int number = Integer.parseInt(normalized);
            // 检查 `number < 1 || number > max`；条件满足时拒绝当前输入或状态。
            if (number < 1 || number > max) throw new NumberFormatException();
            // 返回 数值，作为当前方法的处理结果。
            return number;
        // 捕获 NumberFormatException ex，进入下方统一转换或资源处理逻辑。
        } catch (NumberFormatException ex) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw validation(field + " is outside the supported range.");
        }
    }
    // 解析 ISO 本地日期时间；缺失时保留空值，格式不合法时返回参数错误。
    private LocalDateTime time(String value, String field) {
        // 计算规范化值（String）：`clean(value)`。
        String normalized = clean(value);
        // 根据 规范化值未提供 决定是否执行此分支。
        if (normalized == null) return null;
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try { return LocalDateTime.parse(normalized); }
        // 捕获 DateTimeParseException ex) { throw validation(field + " must be an ISO local date-time."，进入下方统一转换或资源处理逻辑。
        catch (DateTimeParseException ex) { throw validation(field + " must be an ISO local date-time."); }
    }
    // 生成参数校验失败的统一业务异常。
    private ApiException validation(String message) { return new ApiException(ErrorCode.VALIDATION_FAILED, message); }
}
