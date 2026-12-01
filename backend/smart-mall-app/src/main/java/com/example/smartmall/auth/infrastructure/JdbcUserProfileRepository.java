// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 UserProfileRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository;
// 引入 StoredUserProfile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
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
// 用户个人资料：实现数据库、缓存或密码学等基础设施适配。
public class JdbcUserProfileRepository implements UserProfileRepository {

    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
    public JdbcUserProfileRepository(JdbcTemplate jdbcTemplate) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 从实时角色权限关系核实用户能否访问自己的资料。
    public boolean canAccessOwnProfile(long actorId) {
        // 查询用户、用户角色关联、角色；动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按 ID 查询仍有效的用户资料。
    public Optional<StoredUserProfile> findActiveById(long userId) {
        // 查询用户；动态值通过参数绑定传入。
        List<StoredUserProfile> rows = jdbcTemplate.query("""
                SELECT id, username, mobile_cipher, nickname, status, version
                FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new StoredUserProfile(
                // 传入数据库列 id 的值，对应上方调用或结果构造中的参数。
                resultSet.getLong("id"),
                // 传入数据库列 username 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("username"),
                // 传入数据库列 mobile_cipher 的值，对应上方调用或结果构造中的参数。
                resultSet.getBytes("mobile_cipher"),
                // 传入数据库列 nickname 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("nickname"),
                // 传入数据库列 status 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("status"),
                // 传入数据库列 version 的值，对应上方调用或结果构造中的参数。
                resultSet.getLong("version")), userId);
        // 按查询是否命中返回可选记录，避免直接访问空结果。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按用户 ID 和预期版本更新昵称，并递增资料版本。
    public boolean updateNickname(long userId, String nickname, long expectedVersion) {
        // 按条件更新用户；用预期版本实现并发条件检查，动态值通过参数绑定传入。
        return jdbcTemplate.update("""
                UPDATE sys_user
                SET nickname = ?, version = version + 1
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL AND version = ?
                """, nickname, userId, expectedVersion) == 1;
    }
}
