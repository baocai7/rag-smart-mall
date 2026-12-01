// 声明AccessTokenIssuer所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 AccessToken：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessToken;
// 引入 AccessTokenIssuer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 AuthTokenProperties：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthTokenProperties;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 SignatureAlgorithm：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
// 引入 JwsHeader：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.oauth2.jwt.JwsHeader;
// 引入 JwtClaimsSet：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
// 引入 JwtEncoder：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.oauth2.jwt.JwtEncoder;
// 引入 JwtEncoderParameters：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 访问令牌签发：构造 RS256 头及签发方、接收方、主体、唯一标识和有效期声明，通过注入的 JWT 编码器签名。
public class Rs256AccessTokenIssuer implements AccessTokenIssuer {

    // 声明JWT 签名编码器依赖，由构造器注入后供业务使用。
    private final JwtEncoder encoder;
    // 声明认证令牌参数绑定配置依赖，由构造器注入后供业务使用。
    private final AuthTokenProperties properties;
    // 声明JWT 唯一标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator tokenIdGenerator;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;

    // 通过构造器接收AccessTokenIssuer所需依赖，并保存供后续业务调用。
    public Rs256AccessTokenIssuer(
            // 接收JWT 签名编码器，供本方法或记录组件使用。
            JwtEncoder encoder,
            // 接收认证令牌参数绑定配置，供本方法或记录组件使用。
            AuthTokenProperties properties,
            // 接收JWT 唯一标识生成器，供本方法或记录组件使用。
            TraceIdGenerator tokenIdGenerator,
            // 接收可注入时钟，供本方法或记录组件使用。
            Clock clock) {
        // 保存JWT 签名编码器依赖或配置，供实例方法复用。
        this.encoder = encoder;
        // 保存认证令牌参数绑定配置依赖或配置，供实例方法复用。
        this.properties = properties;
        // 保存JWT 唯一标识生成器依赖或配置，供实例方法复用。
        this.tokenIdGenerator = tokenIdGenerator;
        // 保存可注入时钟依赖或配置，供实例方法复用。
        this.clock = clock;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 签发AccessTokenIssuer。
    public AccessToken issue(long userId, String username, List<String> roles) {
        // 取得注入时钟的当前时间，保存为令牌签发时间供后续使用。
        Instant issuedAt = clock.instant();
        // 取得令牌签发时间经 plus 处理得到的业务值，保存为失效时间供后续使用。
        Instant expiresAt = issuedAt.plus(properties.accessTtl());
        // 取得JwsHeader经 with 处理得到的业务值，保存为JWT 头供后续使用。
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                // 声明 JWT 签名密钥标识。
                .keyId(properties.keyId())
                // 完成当前构造器并生成不可变对象。
                .build();
        // 取得JwtClaimsSet中的builder，保存为JWT 声明集供后续使用。
        JwtClaimsSet claims = JwtClaimsSet.builder()
                // 声明 JWT 签发方。
                .issuer(properties.issuer())
                // 声明 JWT 允许的接收方。
                .audience(List.of(properties.audience()))
                // 以用户 ID 标识 JWT 主体。
                .subject(Long.toUnsignedString(userId))
                // 为 JWT 设置独立唯一标识。
                .id(tokenIdGenerator.next())
                // 记录 JWT 的签发时间。
                .issuedAt(issuedAt)
                // 限制 JWT 在签发时刻之前不可用。
                .notBefore(issuedAt)
                // 记录 JWT 的过期时间。
                .expiresAt(expiresAt)
                // 写入约定的用户名或角色声明。
                .claim("username", username)
                // 写入约定的用户名或角色声明。
                .claim("roles", List.copyOf(roles))
                // 完成当前构造器并生成不可变对象。
                .build();
        // 取得JWT 签名编码器经 encode 处理得到的业务值，保存为当前待校验值供后续使用。
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        // 构造并返回访问令牌对象，字段按下方实参组织。
        return new AccessToken(value, expiresAt);
    }
}
