// 声明用户角色管理所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 IdWorker：生成分布式业务主键或使用持久化工具。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 UserRoleAdministrationRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
// 引入 JsonProcessingException：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 OptionalLong：使用集合、可选值、编码及文本工具。
import java.util.OptionalLong;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 用户角色管理：实现数据库、缓存或密码学等基础设施适配。
public class JdbcUserRoleAdministrationRepository implements UserRoleAdministrationRepository {

    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbcTemplate;
    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper objectMapper;

    // 通过构造器接收用户角色管理所需依赖，并保存供后续业务调用。
    public JdbcUserRoleAdministrationRepository(
            // 接收JDBC 数据库访问器，供本方法或记录组件使用。
            JdbcTemplate jdbcTemplate,
            // 接收JSON 编解码器，供本方法或记录组件使用。
            ObjectMapper objectMapper) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbcTemplate = jdbcTemplate;
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.objectMapper = objectMapper;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按数据库中当前用户、角色及权限关系核实管理权限。
    public boolean mayManage(long actor) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据，动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='rbac:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actor));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 加锁读取platformAdminRole。
    public OptionalLong lockPlatformAdminRole() {
        // 取得JDBC 数据库访问器经 query 处理得到的业务值，保存为角色 ID供后续使用。
        Long roleId = jdbcTemplate.query(
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "SELECT id FROM sys_role WHERE role_code = 'PLATFORM_ADMIN' AND status = 'ACTIVE' FOR UPDATE",
                // 传入数据库列 对应字段 的值，对应上方调用或结果构造中的参数。
                resultSet -> resultSet.next() ? resultSet.getLong(1) : null);
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return roleId == null ? OptionalLong.empty() : OptionalLong.of(roleId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 加锁读取用户数据。
    public Optional<ManagedUser> lockUser(long userId) {
        // 查询用户；使用行锁串行化并发修改，动态值通过参数绑定传入。
        List<ManagedUser> rows = jdbcTemplate.query("""
                SELECT id, status FROM sys_user
                WHERE id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNum) -> new ManagedUser(
                // 传入数据库列 id 的值、数据库列 status 的值，按上方方法或记录构造器的参数顺序绑定。
                resultSet.getLong("id"), resultSet.getString("status")), userId);
        // 按查询是否命中返回可选记录，避免直接访问空结果。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查询有效角色编码到 ID 的映射。
    public List<RoleDefinition> findActiveRoles() {
        // 查询角色。
        return jdbcTemplate.query("""
                SELECT id, role_code FROM sys_role
                WHERE status = 'ACTIVE' ORDER BY role_code
                """, (resultSet, rowNum) -> new RoleDefinition(
                // 传入数据库列 id 的值、数据库列 role_code 的值，按上方方法或记录构造器的参数顺序绑定。
                resultSet.getLong("id"), resultSet.getString("role_code")));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查询assignedRoleCodes。
    public Set<String> findAssignedRoleCodes(long userId) {
        // 查询用户角色关联、角色；动态值通过参数绑定传入。
        return Set.copyOf(jdbcTemplate.queryForList("""
                SELECT r.role_code
                FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id
                WHERE ur.user_id = ? ORDER BY r.role_code
                """, String.class, userId));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 加锁读取activePlatformAdminUsers。
    public List<Long> lockActivePlatformAdminUsers(long platformAdminRoleId) {
        // 查询用户角色关联、用户；使用行锁串行化并发修改，动态值通过参数绑定传入。
        return jdbcTemplate.query("""
                SELECT u.id
                FROM sys_user_role ur JOIN sys_user u ON u.id = ur.user_id
                WHERE ur.role_id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                ORDER BY u.id FOR UPDATE
                """, (resultSet, rowNum) -> resultSet.getLong(1), platformAdminRoleId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 替换角色集合。
    public void replaceRoles(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收roleIds，供本方法或记录组件使用。
            List<Long> roleIds,
            // 接收操作者用户 ID，供本方法或记录组件使用。
            long actorUserId,
            // 接收角色分配时间，供本方法或记录组件使用。
            LocalDateTime assignedAt) {
        // 按条件删除用户角色关联关联记录；动态值通过参数绑定传入。
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        // 逐项处理roleIds，使每条记录遵循相同业务规则。
        for (long roleId : roleIds) {
            // 向用户角色关联写入记录；动态值通过参数绑定传入。
            requireSingleRow(jdbcTemplate.update("""
                    INSERT INTO sys_user_role (user_id, role_id, assigned_by, assigned_at)
                    VALUES (?, ?, ?, ?)
                    """, userId, roleId, actorUserId, assignedAt), "user role");
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // revokeRefreshSessions。
    public int revokeRefreshSessions(long userId, LocalDateTime revokedAt) {
        // 按条件更新刷新会话；动态值通过参数绑定传入。
        return jdbcTemplate.update("""
                UPDATE sys_auth_session
                SET status = 'REVOKED', revoked_at = ?
                WHERE user_id = ? AND status IN ('ACTIVE', 'ROTATED')
                """, revokedAt, userId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 追加roleChangeAudit。
    public void appendRoleChangeAudit(RoleChangeAudit audit) {
        // 向审计日志写入记录；动态值通过参数绑定传入。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_audit_log
                  (id, trace_id, actor_user_id, actor_role_code, action_code,
                   target_type, target_id, result_code, before_json, after_json, created_at)
                VALUES
                  (?, ?, ?, ?, 'USER_ROLES_REPLACED', 'SYS_USER', ?, 'SUCCESS', ?, ?, ?)
                """, IdWorker.getId(), audit.traceId(), audit.actorUserId(), audit.actorRoleCode(),
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、生成仅含允许审计字段的配置 JSON的结果，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(audit.targetUserId()), auditJson(audit.beforeRoleCodes()),
                // 传入生成仅含允许审计字段的配置 JSON的结果、audit经 createdAt 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                auditJson(audit.afterRoleCodes()), audit.createdAt()), "role change audit");
    }

    // 生成仅含允许审计字段的配置 JSON。
    private String auditJson(Set<String> roleCodes) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 返回业务对象序列化后的 JSON 文本。
            return objectMapper.writeValueAsString(Map.of(
                    // 传入约定的文本或状态常量、按映射、过滤或排序规则处理后的集合，按上方方法或记录构造器的参数顺序绑定。
                    "roleCodes", roleCodes.stream().sorted().toList()));
        // 处理文件读写或 JSON 编解码失败，按本分支约定报错或保留清理进度。
        } catch (JsonProcessingException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Role audit JSON could not be serialized", exception);
        }
    }

    // 要求数据库恰好变更一行，防止丢失更新被当作成功。
    private void requireSingleRow(int affectedRows, String operation) {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (affectedRows != 1) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
