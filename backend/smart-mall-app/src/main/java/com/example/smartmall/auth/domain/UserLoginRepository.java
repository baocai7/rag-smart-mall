// 声明用户名或手机号登录所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义用户名或手机号登录端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface UserLoginRepository {

    // 按标准化用户名加锁查询登录账号。
    Optional<LoginAccount> findByUsernameForUpdate(String normalizedUsername);

    // 按手机号摘要加锁查询登录账号。
    Optional<LoginAccount> findByMobileHashForUpdate(byte[] mobileHash);

    // 按失败窗口更新错误次数，达到上限时写入锁定状态与截止时间。
    void recordFailure(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收本次累计登录失败次数，供本方法或记录组件使用。
            int failedCount,
            // 接收失败计数窗口开始时间，供本方法或记录组件使用。
            LocalDateTime windowStartedAt,
            // 接收状态编码，供本方法或记录组件使用。
            String status,
            // 接收账号锁定截止时间，供本方法或记录组件使用。
            LocalDateTime lockedUntil);

    // 记录登录成功并复位失败计数及锁定信息。
    void recordSuccess(long userId, LocalDateTime loginAt);

    // 读取用户当前有效的角色编码。
    List<String> findActiveRoleCodes(long userId);
}
