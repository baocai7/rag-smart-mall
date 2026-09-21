package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.LoginAccount;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface UserLoginMapper {

    @Select("""
            SELECT id,
                   username,
                   password_hash AS passwordHash,
                   status,
                   failed_login_count AS failedLoginCount,
                   failed_login_window_started_at AS failedLoginWindowStartedAt,
                   locked_until AS lockedUntil
            FROM sys_user
            WHERE username = #{username} AND deleted_at IS NULL
            FOR UPDATE
            """)
    LoginAccount findByUsernameForUpdate(@Param("username") String username);

    @Select("""
            SELECT id,
                   username,
                   password_hash AS passwordHash,
                   status,
                   failed_login_count AS failedLoginCount,
                   failed_login_window_started_at AS failedLoginWindowStartedAt,
                   locked_until AS lockedUntil
            FROM sys_user
            WHERE mobile_hash = #{mobileHash} AND deleted_at IS NULL
            FOR UPDATE
            """)
    LoginAccount findByMobileHashForUpdate(@Param("mobileHash") byte[] mobileHash);

    @Update("""
            UPDATE sys_user
            SET failed_login_count = #{failedCount},
                failed_login_window_started_at = #{windowStartedAt},
                status = #{status},
                locked_until = #{lockedUntil}
            WHERE id = #{userId} AND deleted_at IS NULL
            """)
    int updateFailure(
            @Param("userId") long userId,
            @Param("failedCount") int failedCount,
            @Param("windowStartedAt") LocalDateTime windowStartedAt,
            @Param("status") String status,
            @Param("lockedUntil") LocalDateTime lockedUntil);

    @Update("""
            UPDATE sys_user
            SET failed_login_count = 0,
                failed_login_window_started_at = NULL,
                status = 'ACTIVE',
                locked_until = NULL,
                last_login_at = #{loginAt}
            WHERE id = #{userId} AND deleted_at IS NULL
            """)
    int updateSuccess(@Param("userId") long userId, @Param("loginAt") LocalDateTime loginAt);

    @Select("""
            SELECT r.role_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId} AND r.status = 'ACTIVE'
            ORDER BY r.role_code
            """)
    List<String> findActiveRoleCodes(@Param("userId") long userId);
}
