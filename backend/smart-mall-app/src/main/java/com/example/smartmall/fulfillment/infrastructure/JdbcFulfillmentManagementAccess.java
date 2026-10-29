package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFulfillmentManagementAccess implements FulfillmentManagementAccess {
    private final JdbcTemplate jdbc;

    public JdbcFulfillmentManagementAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WarehouseAccessScope> findCurrentScope(long userId) {
        return jdbc.query("""
                SELECT MAX(CASE WHEN r.role_code='PLATFORM_ADMIN' THEN 1 ELSE 0 END)
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id=u.id
                JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                  AND 2=(
                    SELECT COUNT(DISTINCT p.permission_code)
                    FROM sys_user_role granted
                    JOIN sys_role gr ON gr.id=granted.role_id AND gr.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=gr.id
                    JOIN sys_permission p ON p.id=rp.permission_id
                    WHERE granted.user_id=u.id
                      AND p.permission_code IN ('fulfillment:manage','order:read-authorized')
                  )
                HAVING COUNT(*)>0
                """, rs -> rs.next()
                        ? Optional.of(new WarehouseAccessScope(userId, rs.getInt(1)==1))
                        : Optional.empty(), userId);
    }

    @Override
    public Optional<WarehouseAccessScope> findMockLogisticsScope(long userId) {
        return jdbc.query("""
                SELECT 1
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id=u.id
                JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  AND r.role_code='PLATFORM_ADMIN'
                WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1 FROM sys_user_role granted
                    JOIN sys_role gr ON gr.id=granted.role_id AND gr.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=gr.id
                    JOIN sys_permission p ON p.id=rp.permission_id
                    WHERE granted.user_id=u.id AND p.permission_code='fulfillment:manage'
                  )
                LIMIT 1
                """, rs -> rs.next()
                        ? Optional.of(new WarehouseAccessScope(userId,true))
                        : Optional.empty(), userId);
    }
}
