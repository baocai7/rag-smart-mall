// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeManagementAccess：KnowledgeManagementAccess的领域数据与业务约束。
import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 从当前有效用户、角色和权限关联读取知识管理授权，独立短事务可观察已提交的权限撤销。
public class JdbcKnowledgeManagementAccess implements KnowledgeManagementAccess {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;
    // 构造JdbcKnowledgeManagementAccess，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeManagementAccess(JdbcTemplate jdbc) {
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc = jdbc;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 使用独立短事务读取数据，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 按数据库实时有效用户、角色与权限读取知识管理角色。
    public String currentManagerRole(long actorId) {
        // 从 sys_user、sys_user_role、sys_role、sys_role_permission 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT r.role_code FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                 WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                   AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR','CUSTOMER_SERVICE')
                   AND EXISTS (SELECT 1 FROM sys_user_role granted
                     JOIN sys_role gr ON gr.id=granted.role_id AND gr.status='ACTIVE'
                     JOIN sys_role_permission rp ON rp.role_id=gr.id
                     JOIN sys_permission p ON p.id=rp.permission_id
                     WHERE granted.user_id=u.id AND p.permission_code='knowledge:manage')
                 ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 WHEN 'PRODUCT_OPERATOR' THEN 1 ELSE 2 END LIMIT 1
                """,rs -> rs.next() ? rs.getString(1) : null,actorId);
    }
}
