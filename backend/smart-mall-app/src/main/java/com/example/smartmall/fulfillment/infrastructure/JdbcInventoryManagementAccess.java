package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.InventoryManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcInventoryManagementAccess implements InventoryManagementAccess {
    private final JdbcTemplate jdbc;

    public JdbcInventoryManagementAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WarehouseAccessScope> findCurrentScope(long userId) {
        return jdbc.query("""
                SELECT MAX(CASE WHEN r.role_code = 'PLATFORM_ADMIN' THEN 1 ELSE 0 END)
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id
                JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE'
                WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1 FROM sys_user_role granted
                    JOIN sys_role gr ON gr.id = granted.role_id AND gr.status = 'ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id = gr.id
                    JOIN sys_permission p ON p.id = rp.permission_id
                    WHERE granted.user_id = u.id AND p.permission_code = 'inventory:manage'
                  )
                HAVING COUNT(*) > 0
                """, rs -> rs.next()
                        ? Optional.of(new WarehouseAccessScope(userId, rs.getInt(1) == 1))
                        : Optional.empty(), userId);
    }
}
