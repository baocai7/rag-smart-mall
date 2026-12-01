// 声明当前登录用户资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 AuthMeRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthMeRepository;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 当前登录用户资料：实现数据库、缓存或密码学等基础设施适配。
public class JdbcAuthMeRepository implements AuthMeRepository {

    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造器接收当前登录用户资料所需依赖，并保存供后续业务调用。
    public JdbcAuthMeRepository(JdbcTemplate jdbcTemplate) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 核实用户当前仍拥有读取目录的权限。
    public boolean canReadCatalog(long actorId) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据，动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:read'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 读取当前有效用户的基础资料。
    public Optional<AuthMeRecord> findActiveMe(long actorId) {
        // 查询用户；动态值通过参数绑定传入。
        List<AuthMeRecord> rows = jdbcTemplate.query("""
                SELECT id, username
                FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new AuthMeRecord(
                // 传入数据库列 id 的值，对应上方调用或结果构造中的参数。
                resultSet.getLong("id"),
                // 传入数据库列 username 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("username")), actorId);
        // 按查询是否命中返回可选记录，避免直接访问空结果。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
