// 声明认证令牌参数所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 ConfigurationProperties：将外部配置绑定为类型化参数。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 按配置前缀绑定类型化参数，供业务读取有效期或安全策略。
@ConfigurationProperties(prefix = "smart-mall.security.tokens")
// 通过构造器接收认证令牌参数所需依赖，并保存供后续业务调用。
public record AuthTokenProperties(
        // 接收JWT 签发方，供本方法或记录组件使用。
        String issuer,
        // 接收JWT 接收方，供本方法或记录组件使用。
        String audience,
        // 接收JWT 签名密钥标识，供本方法或记录组件使用。
        String keyId,
        // 接收访问令牌有效期，供本方法或记录组件使用。
        Duration accessTtl,
        // 接收刷新会话有效期，供本方法或记录组件使用。
        Duration refreshTtl,
        // 接收刷新令牌 Cookie 名称，供本方法或记录组件使用。
        String refreshCookieName,
        // 接收CSRF Cookie 名称，供本方法或记录组件使用。
        String csrfCookieName,
        // 接收Cookie 是否仅通过 HTTPS 传输，供本方法或记录组件使用。
        boolean secureCookies) {
}
