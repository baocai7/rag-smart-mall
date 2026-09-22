package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.RefreshSession;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface AuthSessionMapper {

    @Insert("""
            INSERT INTO sys_auth_session
              (id, user_id, token_family_id, refresh_token_hash, client_ip_hash,
               user_agent_hash, status, expires_at, revoked_at, created_at)
            VALUES
              (#{id}, #{userId}, #{tokenFamilyId}, #{refreshTokenHash}, #{clientIpHash},
               #{userAgentHash}, #{status}, #{expiresAt}, #{revokedAt}, #{createdAt})
            """)
    int insert(RefreshSession session);

    @Select("""
            SELECT id,
                   user_id AS userId,
                   token_family_id AS tokenFamilyId,
                   refresh_token_hash AS refreshTokenHash,
                   client_ip_hash AS clientIpHash,
                   user_agent_hash AS userAgentHash,
                   status,
                   expires_at AS expiresAt,
                   revoked_at AS revokedAt,
                   created_at AS createdAt
            FROM sys_auth_session
            WHERE refresh_token_hash = #{refreshTokenHash}
            FOR UPDATE
            """)
    RefreshSession findByRefreshTokenHashForUpdate(
            @Param("refreshTokenHash") byte[] refreshTokenHash);

    @Update("""
            UPDATE sys_auth_session
            SET status = 'ROTATED'
            WHERE id = #{sessionId}
              AND status = 'ACTIVE'
              AND created_at <= #{rotatedAt}
            """)
    int markRotated(
            @Param("sessionId") long sessionId,
            @Param("rotatedAt") LocalDateTime rotatedAt);

    @Update("""
            UPDATE sys_auth_session
            SET status = 'REVOKED', revoked_at = #{revokedAt}
            WHERE token_family_id = #{tokenFamilyId}
              AND status IN ('ACTIVE', 'ROTATED')
            """)
    int revokeFamily(
            @Param("tokenFamilyId") String tokenFamilyId,
            @Param("revokedAt") LocalDateTime revokedAt);

    @Select("""
            SELECT id, username
            FROM sys_user
            WHERE id = #{userId}
              AND status = 'ACTIVE'
              AND deleted_at IS NULL
            """)
    SessionAccountRow findActiveAccount(@Param("userId") long userId);

    @Select("""
            SELECT r.role_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId} AND r.status = 'ACTIVE'
            ORDER BY r.role_code
            """)
    List<String> findActiveRoleCodes(@Param("userId") long userId);

    record SessionAccountRow(long id, String username) {
    }
}
