// 声明登录安全参数所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 ConfigurationProperties：将外部配置绑定为类型化参数。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 按配置前缀绑定类型化参数，供业务读取有效期或安全策略。
@ConfigurationProperties(prefix = "smart-mall.security.login")
// 通过构造器接收登录安全参数所需依赖，并保存供后续业务调用。
public record LoginSecurityProperties(
        // 接收锁定账号的最大失败次数，供本方法或记录组件使用。
        int maxFailures,
        // 接收登录失败统计窗口，供本方法或记录组件使用。
        Duration failureWindow,
        // 接收账号锁定时长，供本方法或记录组件使用。
        Duration lockDuration,
        // 接收单个 IP 的尝试次数上限，供本方法或记录组件使用。
        int ipMaxAttempts,
        // 接收单个账号的尝试次数上限，供本方法或记录组件使用。
        int accountMaxAttempts,
        // 接收登录限流计数窗口，供本方法或记录组件使用。
        Duration rateWindow) {
}
