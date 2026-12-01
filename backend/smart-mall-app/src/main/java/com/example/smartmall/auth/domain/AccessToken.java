// 声明访问令牌所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;

// 通过构造器接收访问令牌所需依赖，并保存供后续业务调用。
public record AccessToken(String value, Instant expiresAt) {
}
