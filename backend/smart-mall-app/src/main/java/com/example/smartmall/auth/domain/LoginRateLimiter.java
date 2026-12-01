// 声明登录 IP 与账号限流所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义登录 IP 与账号限流端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface LoginRateLimiter {

    // 分别检查客户端地址与账号在当前登录窗口内的尝试次数。
    void checkAllowed(String clientAddress, String normalizedAccount);
}
