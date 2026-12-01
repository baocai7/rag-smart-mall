// 声明工作台快捷入口所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 DashboardShortcutRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardShortcutRepository;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MapSqlParameterSource：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
// 引入 NamedParameterJdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 工作台快捷入口：实现数据库、缓存或密码学等基础设施适配。
public class JdbcDashboardShortcutRepository implements DashboardShortcutRepository {
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final NamedParameterJdbcTemplate jdbc;
    // 通过构造器接收工作台快捷入口所需依赖，并保存供后续业务调用。
    public JdbcDashboardShortcutRepository(JdbcTemplate jdbc) { this.jdbc = new NamedParameterJdbcTemplate(jdbc); }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实当前数据库授权是否允许读取。
    public boolean mayRead(long actor, Set<String> codes) {
        // 若快捷入口编码集合为空，立即返回或拒绝继续处理。
        if (codes == null || codes.isEmpty()) return false;
        // 逐项处理快捷入口编码集合，使每条记录遵循相同业务规则。
        for (String code : codes) {
            // 若当前表达式确定的业务值，立即返回或拒绝继续处理。
            if (!granted(actor, code)) return false;
        }
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return true;
    }

    // granted。
    private boolean granted(long actor, String code) {
        // 按枚举或状态选择相应的业务值，分支涵盖下方支持的类型。
        return switch (code == null ? "" : code) {
            // 为 case "CATALOG_PRODUCTS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "CATALOG_PRODUCTS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage"));
            // 为 case "PRODUCT_INDEX_JOBS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "PRODUCT_INDEX_JOBS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("catalog:manage", "index-job:manage"));
            // 为 case "KNOWLEDGE_SOURCES", "KNOWLEDGE_JOBS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "KNOWLEDGE_SOURCES", "KNOWLEDGE_JOBS" -> granted(actor, "PRODUCT_OPERATOR", Set.of("knowledge:manage"));
            // 为 case "SUPPORT_CONVERSATIONS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "SUPPORT_CONVERSATIONS" -> granted(actor, "CUSTOMER_SERVICE", Set.of("cs-conversation:read"));
            // 为 case "FAQ_REVIEW" 返回此分支定义的权限、路由、状态或有效性判定。
            case "FAQ_REVIEW" -> granted(actor, "CUSTOMER_SERVICE", Set.of("faq:manage"));
            // 为 case "FULFILLMENT_QUEUE" 返回此分支定义的权限、路由、状态或有效性判定。
            case "FULFILLMENT_QUEUE" -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("fulfillment:manage"));
            // 为 case "INVENTORY_ADJUSTMENTS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "INVENTORY_ADJUSTMENTS" -> granted(actor, "FULFILLMENT_OPERATOR", Set.of("inventory:manage"));
            // 为 case "PLATFORM_HEALTH" 返回此分支定义的权限、路由、状态或有效性判定。
            case "PLATFORM_HEALTH" -> granted(actor, "PLATFORM_ADMIN", Set.of("health:read"));
            // 为 case "AUDIT_LOGS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "AUDIT_LOGS" -> granted(actor, "PLATFORM_ADMIN", Set.of("audit:read"));
            // 为 case "RBAC_ASSIGNMENTS" 返回此分支定义的权限、路由、状态或有效性判定。
            case "RBAC_ASSIGNMENTS" -> granted(actor, "PLATFORM_ADMIN", Set.of("rbac:manage"));
            // 为 default 返回此分支定义的权限、路由、状态或有效性判定。
            default -> false;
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
