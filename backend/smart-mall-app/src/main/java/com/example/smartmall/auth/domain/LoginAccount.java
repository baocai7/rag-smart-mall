// 声明登录校验所需账号状态所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收登录校验所需账号状态所需依赖，并保存供后续业务调用。
public record LoginAccount(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收规范化用户名，供本方法或记录组件使用。
        String username,
        // 接收不可逆密码散列，供本方法或记录组件使用。
        String passwordHash,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收累计登录失败次数，供本方法或记录组件使用。
        int failedLoginCount,
        // 接收登录失败窗口开始时间，供本方法或记录组件使用。
        LocalDateTime failedLoginWindowStartedAt,
        // 接收账号锁定截止时间，供本方法或记录组件使用。
        LocalDateTime lockedUntil) {
}
