// 声明登录限流和账号锁定策略所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;

// 通过构造器接收登录限流和账号锁定策略所需依赖，并保存供后续业务调用。
public record LoginPolicy(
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

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public LoginPolicy {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (maxFailures < 1 || ipMaxAttempts < 1 || accountMaxAttempts < 1) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("Login limits must be positive");
        }
        // 若登录失败统计窗口经 isNegative 处理得到的业务值，进入此分支处理。
        if (failureWindow.isNegative() || failureWindow.isZero()
                // 继续以或组合条件：账号锁定时长经 isNegative 处理得到的业务值。
                || lockDuration.isNegative() || lockDuration.isZero()
                // 继续以或组合条件：登录限流计数窗口经 isNegative 处理得到的业务值。
                || rateWindow.isNegative() || rateWindow.isZero()) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("Login durations must be positive");
        }
    }
}
