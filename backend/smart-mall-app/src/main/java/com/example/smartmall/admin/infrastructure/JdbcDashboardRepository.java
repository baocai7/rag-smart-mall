// 声明工作台指标所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 DashboardMetric：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardMetric;
// 引入 DashboardRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardRepository;
// 引入 EnumMap：使用集合、可选值、编码及文本工具。
import java.util.EnumMap;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Collectors：使用集合、可选值、编码及文本工具。
import java.util.stream.Collectors;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MapSqlParameterSource：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 NamedParameterJdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

/** Authorized read-model projections only; a single database round trip bounds failure latency. */
// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 工作台指标：实现数据库、缓存或密码学等基础设施适配。
public class JdbcDashboardRepository implements DashboardRepository {
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final NamedParameterJdbcTemplate jdbc;
    // 通过构造器接收工作台指标所需依赖，并保存供后续业务调用。
    public JdbcDashboardRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实当前数据库授权是否允许读取。
    public boolean mayRead(long actor, Set<DashboardMetric> requested) {
        // 若requested为空，立即返回或拒绝继续处理。
        if (requested == null || requested.isEmpty()) return false;
        // 逐项处理requested，使每条记录遵循相同业务规则。
        for (DashboardMetric metric : requested) {
            // 若当前表达式确定的业务值，立即返回或拒绝继续处理。
            if (!granted(actor, metric)) return false;
        }
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return true;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明requested，用于当前请求、记录组件或方法参数传递。
    public Map<DashboardMetric, Long> counts(Set<DashboardMetric> requested, long userId, boolean allWarehouses) {
        // 若requested中没有记录，立即返回或拒绝继续处理。
        if (requested.isEmpty()) return Map.of();
        // 取得按映射、过滤或排序规则处理后的集合，保存为columns供后续使用。
        String columns = requested.stream().sorted().map(metric -> "(" + countSql(metric, allWarehouses) + ") AS " + metric.name())
                // 将流结果收集为指定集合。
                .collect(Collectors.joining(","));
        // 取得MapSqlParameterSource对象，保存为单条查询结果供后续使用。
        Map<String, Object> row = jdbc.queryForMap("SELECT " + columns, new MapSqlParameterSource("userId", userId));
        // 取得EnumMap对象，保存为待聚合的数据供后续使用。
        Map<DashboardMetric, Long> values = new EnumMap<>(DashboardMetric.class);
        // 仅从统计结果中取出已经授权的指标，并转换为 long 计数。
        requested.forEach(metric -> values.put(metric, ((Number) row.get(metric.name())).longValue()));
        // 返回待聚合的数据。
        return values;
    }

    // 统计动态查询 SQL。
    private String countSql(DashboardMetric metric, boolean allWarehouses) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch (metric) {
            // 为 case CATALOG_REVIEW, PRODUCT_INDEX_FAILURES, KNOWLEDGE_INDEX_FAILURES, PLATFORM_ALERTS, SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW, PRODUCT_INDEX_FAILURES, KNOWLEDGE_INDEX_FAILURES, PLATFORM_ALERTS, SUPPORT_ACTIVE -> DashboardTaskReadSql.count(metric);
            // 为 case FULFILLMENT_WAITING 返回此分支定义的权限、路由、状态或有效性判定。
            case FULFILLMENT_WAITING -> "SELECT COUNT(*) "+DashboardTaskReadSql.fulfillmentFromWhere(allWarehouses);
        };
    }

    // granted。
    private boolean granted(long actor, DashboardMetric metric) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch (metric) {
            // 为 case CATALOG_REVIEW 返回此分支定义的权限、路由、状态或有效性判定。
            case CATALOG_REVIEW -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            // 为 case PRODUCT_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case PRODUCT_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            // 为 case KNOWLEDGE_INDEX_FAILURES 返回此分支定义的权限、路由、状态或有效性判定。
            case KNOWLEDGE_INDEX_FAILURES -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage", "index-job:manage"));
            // 为 case SUPPORT_ACTIVE 返回此分支定义的权限、路由、状态或有效性判定。
            case SUPPORT_ACTIVE -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            // 为 case FULFILLMENT_WAITING 返回此分支定义的权限、路由、状态或有效性判定。
            case FULFILLMENT_WAITING -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            // 为 case PLATFORM_ALERTS 返回此分支定义的权限、路由、状态或有效性判定。
            case PLATFORM_ALERTS -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read"));
        };
    }

    // granted。
    private boolean granted(long actor, String role, Set<String> permissions) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code=:role
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                    AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code IN (:permissions)
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)=:needed
                """, new MapSqlParameterSource("actor", actor).addValue("role", role)
                // 为参数化 SQL 绑定此处命名参数，数据值不直接拼接成 SQL。
                .addValue("permissions", permissions).addValue("needed", permissions.size()), Boolean.class));
    }
}
