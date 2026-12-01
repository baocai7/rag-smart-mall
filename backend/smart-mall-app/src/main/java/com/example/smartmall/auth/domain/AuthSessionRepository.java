// 声明访问令牌与刷新会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义访问令牌与刷新会话端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AuthSessionRepository {

    // 创建访问令牌与刷新会话记录。
    void create(RefreshSession session);

    // 按刷新令牌摘要锁定会话记录。
    Optional<RefreshSession> findByRefreshTokenHashForUpdate(byte[] refreshTokenHash);

    // 将仍有效的旧刷新会话原子标记为已轮换。
    boolean markRotated(long sessionId, LocalDateTime rotatedAt);

    // 撤销同一令牌族的刷新会话。
    void revokeFamily(String tokenFamilyId, LocalDateTime revokedAt);

    // 读取刷新会话所属的有效账号及角色。
    Optional<SessionAccount> findActiveAccount(long userId);
}
