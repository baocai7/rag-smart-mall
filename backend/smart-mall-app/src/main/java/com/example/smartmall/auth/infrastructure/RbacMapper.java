package com.example.smartmall.auth.infrastructure;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
interface RbacMapper {

    @Select("""
            SELECT u.id AS userId,
                   u.username,
                   r.role_code AS roleCode,
                   p.permission_code AS permissionCode
            FROM sys_user u
            LEFT JOIN sys_user_role ur ON ur.user_id = u.id
            LEFT JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE'
            LEFT JOIN sys_role_permission rp ON rp.role_id = r.id
            LEFT JOIN sys_permission p ON p.id = rp.permission_id
            WHERE u.id = #{userId}
              AND u.status = 'ACTIVE'
              AND u.deleted_at IS NULL
            ORDER BY r.role_code, p.permission_code
            """)
    List<AuthorizationRow> findActiveAuthorization(@Param("userId") long userId);

    record AuthorizationRow(
            long userId,
            String username,
            String roleCode,
            String permissionCode) {
    }
}
