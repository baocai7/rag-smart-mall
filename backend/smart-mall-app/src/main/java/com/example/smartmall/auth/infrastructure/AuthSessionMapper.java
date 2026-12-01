// 声明刷新会话状态的数据库映射所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 RefreshSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RefreshSession;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Insert：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Insert;
// 引入 Mapper：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Mapper;
// 引入 Param：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Param;
// 引入 Select：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Select;
// 引入 Update：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Update;

// 通过该注解声明框架绑定、测试配置或映射规则。
@Mapper
// 定义刷新会话状态的数据库映射端口契约，将业务规则与数据库、缓存或加密实现解耦。
interface AuthSessionMapper {

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Insert("""
            INSERT INTO sys_auth_session
              (id, user_id, token_family_id, refresh_token_hash, client_ip_hash,
               user_agent_hash, status, expires_at, revoked_at, created_at)
            VALUES
              (#{id}, #{userId}, #{tokenFamilyId}, #{refreshTokenHash}, #{clientIpHash},
               #{userAgentHash}, #{status}, #{expiresAt}, #{revokedAt}, #{createdAt})
            """)
    // 持久化新的配置版本并返回记录。
    int insert(RefreshSession session);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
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
    // 按刷新令牌摘要锁定会话记录。
    RefreshSession findByRefreshTokenHashForUpdate(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("refreshTokenHash") byte[] refreshTokenHash);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Update("""
            UPDATE sys_auth_session
            SET status = 'ROTATED'
            WHERE id = #{sessionId}
              AND status = 'ACTIVE'
              AND created_at <= #{rotatedAt}
            """)
    // 将仍有效的旧刷新会话原子标记为已轮换。
    int markRotated(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("sessionId") long sessionId,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("rotatedAt") LocalDateTime rotatedAt);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Update("""
            UPDATE sys_auth_session
            SET status = 'REVOKED', revoked_at = #{revokedAt}
            WHERE token_family_id = #{tokenFamilyId}
              AND status IN ('ACTIVE', 'ROTATED')
            """)
    // 撤销同一令牌族的刷新会话。
    int revokeFamily(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("tokenFamilyId") String tokenFamilyId,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("revokedAt") LocalDateTime revokedAt);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT id, username
            FROM sys_user
            WHERE id = #{userId}
              AND status = 'ACTIVE'
              AND deleted_at IS NULL
            """)
    // 读取刷新会话所属的有效账号及角色。
    SessionAccountRow findActiveAccount(@Param("userId") long userId);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT r.role_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId} AND r.status = 'ACTIVE'
            ORDER BY r.role_code
            """)
    // 读取用户当前有效的角色编码。
    List<String> findActiveRoleCodes(@Param("userId") long userId);

    // 以不可变记录承载刷新会话状态的数据库映射的 SessionAccountRow，供层间传递或形成快照。
    record SessionAccountRow(long id, String username) {
    }
}
