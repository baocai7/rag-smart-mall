// 声明 com.example.smartmall.mcp.application 包，归属应用服务层，组织业务流程。
package com.example.smartmall.mcp.application;

// 引入 McpToolRegistryEntry，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
// 引入 McpToolRegistryRepository，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 LinkedHashMap，用于集合、空值包装或通用工具。
import java.util.LinkedHashMap;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Locale，用于集合、空值包装或通用工具。
import java.util.Locale;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 DataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessException;
// 引入 Service，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Service;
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
// 校验当前用户的平台配置权限，读取有效工具版本并合并角色，在返回前复查身份和授权。
public class McpToolRegistryService {
    // 保存数据访问接口（McpToolRegistryRepository）；由构造器或依赖注入提供。
    private final McpToolRegistryRepository repository;
    // 保存当前身份提供器（CurrentPrincipalProvider）；由构造器或依赖注入提供。
    private final CurrentPrincipalProvider principals;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public McpToolRegistryService(McpToolRegistryRepository repository,
            // 接收当前身份提供器参数（CurrentPrincipalProvider），供当前方法处理。
            CurrentPrincipalProvider principals) {
        // 保存数据访问接口，供当前对象后续方法使用。
        this.repository = repository;
        // 保存当前身份提供器，供当前对象后续方法使用。
        this.principals = principals;
    }

    // 配置当前操作的事务边界；只读、传播级别及隔离级别以注解参数为准。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 规范化角色筛选，确认当前管理权限，合并同一工具的角色，并在返回前复查同一用户的当前权限。
    public List<Tool> list(String roleCode) {
        // 计算role（String）：`normalizeRole(roleCode)`。
        String role = normalizeRole(roleCode);
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算当前操作用户（long）：`authorize()`。
            long actor = authorize();
            // 创建tools（Map<Long, Tool>），初始化参数见当前表达式。
            Map<Long, Tool> tools = new LinkedHashMap<>();
            // 逐个处理 `repository.findActive(role)` 中的 查询行。
            for (McpToolRegistryEntry row : repository.findActive(role)) {
                // 通过 `tools.compute(row.id(), (id, current) -> current == null` 完成当前依赖调用或数据转换。
                tools.compute(row.id(), (id, current) -> current == null
                        // 通过 `? Tool.from(row)` 完成当前依赖调用或数据转换。
                        ? Tool.from(row)
                        // 通过 `: current.withRole(row.roleCode()))` 完成当前依赖调用或数据转换。
                        : current.withRole(row.roleCode()));
            }
            // 防御性复制结果，让结果不受原集合后续修改影响。
            List<Tool> result = List.copyOf(tools.values());
            // 复查身份与授权；具体参数见本行。
            recheck(actor);
            // 返回 结果，作为当前方法的处理结果。
            return result;
        // 捕获 DataAccessException | TransactionException e，进入下方统一转换或资源处理逻辑。
        } catch (DataAccessException | TransactionException e) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw unavailable();
        }
    }

    // 将角色筛选值去除空白并转为大写，再校验长度和字符集合；空值表示不按角色过滤。
    private String normalizeRole(String value) {
        // 根据 value == null || value是空白文本 决定是否执行此分支。
        if (value == null || value.isBlank()) return null;
        // 计算role（String）：`value.strip().toUpperCase(Locale.ROOT)`。
        String role = value.strip().toUpperCase(Locale.ROOT);
        // 检查 `!role.matches("[A-Z][A-Z0-9_]{0,63}")`；条件满足时拒绝当前输入或状态。
        if (!role.matches("[A-Z][A-Z0-9_]{0,63}")) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "roleCode must contain 1-64 uppercase letters, digits or underscores.");
        }
        // 返回 role，作为当前方法的处理结果。
        return role;
    }

    // 要求当前身份具有正数用户 ID，并从数据库检查平台配置管理权限。
    private long authorize() {
        // 创建当前操作用户（long），初始化参数见当前表达式。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 没有可用结果时抛出当前约定异常，拒绝继续使用缺失值。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 检查 `!repository.mayManage(actor)`；条件满足时拒绝当前输入或状态。
        if (!repository.mayManage(actor)) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw denied();
        }
        // 返回 当前操作用户，作为当前方法的处理结果。
        return actor;
    }

    // 再次执行当前授权检查，确认查询期间用户身份没有切换。
    private void recheck(long actor) {
        // 检查 `authorize() != actor`；条件满足时拒绝当前输入或状态。
        if (authorize() != actor) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw denied();
        }
    }

    // 生成当前权限不足的统一业务异常。
    private ApiException denied() {
        // 创建并返回 ApiException 结果，字段值由当前表达式给出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform configuration permission is required.");
    }

    // 生成依赖暂不可用的统一异常，避免把底层连接信息返回给调用方。
    private ApiException unavailable() {
        // 创建并返回 ApiException 结果，字段值由当前表达式给出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "MCP tool registry is currently unavailable.");
    }

    // 声明 Tool record 类型，字段与方法由下方结构定义。
    public record Tool(long id, String toolCode, String name, String description,
            // 定义记录字段 readonly（只读标记），类型为 boolean。
            boolean readonly, String toolStatus, int versionNo, String inputSchema,
            // 定义记录字段 outputSchema（输出约束），类型为 String。
            String outputSchema, String endpointCode, int timeoutMs, int retryLimit,
            // 定义记录字段 concurrencyLimit（并发上限），类型为 int。
            int concurrencyLimit, int cacheTtlSeconds, String redactionRulesJson,
            // 定义记录字段 roleCodes（角色编码列表），类型为 List<String>。
            List<String> roleCodes) {
        // 将传入对象转换为当前层使用的结果结构，逐项映射所需字段。
        static Tool from(McpToolRegistryEntry row) {
            // 创建并返回 Tool 结果，字段值由当前表达式给出。
            return new Tool(row.id(), row.toolCode(), row.name(), row.description(), row.readonly(),
                    // 读取工具状态，用于当前调用的参数或返回值。
                    row.toolStatus(), row.versionNo(), row.inputSchema(), row.outputSchema(),
                    // 读取端点编码，用于当前调用的参数或返回值。
                    row.endpointCode(), row.timeoutMs(), row.retryLimit(), row.concurrencyLimit(),
                    // 读取缓存保留秒数，用于当前调用的参数或返回值。
                    row.cacheTtlSeconds(), row.redactionRulesJson(),
                    // 读取角色编码，用于当前调用的参数或返回值。
                    row.roleCode() == null ? List.of() : List.of(row.roleCode()));
        }

        // 在不重复加入角色的前提下创建新工具结果，保持角色列表去重和排序。
        Tool withRole(String role) {
            // 根据 `role == null || roleCodes.contains(role)` 决定是否执行此分支。
            if (role == null || roleCodes.contains(role)) return this;
            // 创建并返回 Tool 结果，字段值由当前表达式给出。
            return new Tool(id, toolCode, name, description, readonly, toolStatus, versionNo,
                    // 将 `inputSchema, outputSchema, endpointCode, timeoutMs, retryLimit` 作为当前调用的后续参数传入。
                    inputSchema, outputSchema, endpointCode, timeoutMs, retryLimit,
                    // 将 `concurrencyLimit, cacheTtlSeconds, redactionRulesJson` 作为当前调用的后续参数传入。
                    concurrencyLimit, cacheTtlSeconds, redactionRulesJson,
                    // 通过 `java.util.stream.Stream.concat(roleCodes.stream(), java.util.stream.Stream.of(role))` 完成当前依赖调用或数据转换。
                    java.util.stream.Stream.concat(roleCodes.stream(), java.util.stream.Stream.of(role))
                            // 移除相同元素，保持后续结果不重复。
                            .distinct().sorted().toList());
        }
    }
}
