package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcKnowledgeManagementAccess implements KnowledgeManagementAccess {
    private final JdbcTemplate jdbc;
    public JdbcKnowledgeManagementAccess(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public String currentManagerRole(long actorId) {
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
