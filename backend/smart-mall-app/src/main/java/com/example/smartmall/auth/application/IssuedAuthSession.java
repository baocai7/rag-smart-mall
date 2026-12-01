// 声明已签发的令牌及会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;

// 通过构造器接收已签发的令牌及会话所需依赖，并保存供后续业务调用。
public record IssuedAuthSession(
        // 接收用户数据，供本方法或记录组件使用。
        AuthenticatedUser user,
        // 接收访问令牌，供本方法或记录组件使用。
        String accessToken,
        // 接收accessTokenExpiresInSeconds，供本方法或记录组件使用。
        long accessTokenExpiresInSeconds,
        // 接收刷新令牌原文，供本方法或记录组件使用。
        String refreshToken,
        // 接收CSRF 校验值，供本方法或记录组件使用。
        String csrfToken,
        // 接收refreshTokenExpiresAt，供本方法或记录组件使用。
        Instant refreshTokenExpiresAt) {
}
