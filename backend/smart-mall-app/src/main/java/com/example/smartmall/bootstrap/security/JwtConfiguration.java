// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 AuthTokenProperties，用于项目内模块类型。
import com.example.smartmall.auth.application.AuthTokenProperties;
// 引入 JWKSet，用于当前实现所需的第三方类型。
import com.nimbusds.jose.jwk.JWKSet;
// 引入 RSAKey，用于当前实现所需的第三方类型。
import com.nimbusds.jose.jwk.RSAKey;
// 引入 ImmutableJWKSet，用于当前实现所需的第三方类型。
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
// 引入 SecurityContext，用于当前实现所需的第三方类型。
import com.nimbusds.jose.proc.SecurityContext;
// 引入 KeyFactory，用于密码学随机数及密钥处理。
import java.security.KeyFactory;
// 引入 RSAPrivateKey，用于密码学随机数及密钥处理。
import java.security.interfaces.RSAPrivateKey;
// 引入 RSAPublicKey，用于密码学随机数及密钥处理。
import java.security.interfaces.RSAPublicKey;
// 引入 PKCS8EncodedKeySpec，用于密码学随机数及密钥处理。
import java.security.spec.PKCS8EncodedKeySpec;
// 引入 X509EncodedKeySpec，用于密码学随机数及密钥处理。
import java.security.spec.X509EncodedKeySpec;
// 引入 Base64，用于集合、空值包装或通用工具。
import java.util.Base64;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;
// 引入 DelegatingOAuth2TokenValidator，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
// 引入 OAuth2Error，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.core.OAuth2Error;
// 引入 OAuth2TokenValidator，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
// 引入 OAuth2TokenValidatorResult，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
// 引入 Jwt，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.Jwt;
// 引入 JwtClaimValidator，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
// 引入 JwtDecoder，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.JwtDecoder;
// 引入 JwtEncoder，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.JwtEncoder;
// 引入 JwtValidators，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.JwtValidators;
// 引入 NimbusJwtDecoder，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
// 引入 NimbusJwtEncoder，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
// 引入 SignatureAlgorithm，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 配置 RSA JWT 签发与校验：解析公私钥、校验位数及密钥配对，并核验签发者、受众和 kid。
public class JwtConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 解析并核验 RSA 公私钥，绑定 kid 后创建 JWT 签发器。
    JwtEncoder jwtEncoder(SecuritySecretsProperties secrets, AuthTokenProperties properties) {
        // 计算RSA公钥（RSAPublicKey）：`publicKey(secrets.jwtPublicKey())`。
        RSAPublicKey publicKey = publicKey(secrets.jwtPublicKey());
        // 计算RSA私钥（RSAPrivateKey）：`privateKey(secrets.jwtPrivateKey())`。
        RSAPrivateKey privateKey = privateKey(secrets.jwtPrivateKey());
        // 比较 RSA 公私钥模数，拒绝不配对的密钥。
        validatePair(publicKey, privateKey);
        // 创建RSA密钥信息（RSAKey），初始化参数见当前表达式。
        RSAKey rsaKey = new RSAKey.Builder(publicKey)
                // 通过 `.privateKey(privateKey)` 配置或转换当前链中的结果。
                .privateKey(privateKey)
                // 通过 `.keyID(properties.keyId())` 配置或转换当前链中的结果。
                .keyID(properties.keyId())
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
        // 创建并返回 NimbusJwtEncoder 结果，字段值由当前表达式给出。
        return new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(rsaKey)));
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 创建只接受 RS256 的 JWT 解码器，并叠加签发者、受众及 kid 校验。
    JwtDecoder jwtDecoder(SecuritySecretsProperties secrets, AuthTokenProperties properties) {
        // 计算RSA公钥（RSAPublicKey）：`publicKey(secrets.jwtPublicKey())`。
        RSAPublicKey publicKey = publicKey(secrets.jwtPublicKey());
        // 计算JWT解码器（NimbusJwtDecoder）：`NimbusJwtDecoder.withPublicKey(publicKey).signatureAlgorithm(SignatureAlgorithm.RS256).build()`。
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey)
                // 通过 `.signatureAlgorithm(SignatureAlgorithm.RS256)` 配置或转换当前链中的结果。
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();

        // 创建受众校验器（OAuth2TokenValidator<Jwt>），初始化参数见当前表达式。
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "aud", claim -> claim != null && claim.contains(properties.audience()));
        // 创建密钥ID（OAuth2TokenValidator<Jwt>），初始化参数见当前表达式。
        OAuth2TokenValidator<Jwt> keyId = token -> properties.keyId().equals(token.getHeaders().get("kid"))
                // 通过 `? OAuth2TokenValidatorResult.success()` 完成当前依赖调用或数据转换。
                ? OAuth2TokenValidatorResult.success()
                // 通过 `: OAuth2TokenValidatorResult.failure(new OAuth2Error(` 完成当前依赖调用或数据转换。
                : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "invalid_token", "JWT key id is invalid", null));
        // 将组合后的声明校验规则装配到 JWT 解码器。
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                // 通过 `JwtValidators.createDefaultWithIssuer(properties.issuer()), audience, keyId))` 完成当前依赖调用或数据转换。
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audience, keyId));
        // 返回 JWT解码器，作为当前方法的处理结果。
        return decoder;
    }

    // 将 Base64 编码的 X.509 RSA 公钥解析为公钥对象，并检查至少 2048 位。
    private RSAPublicKey publicKey(String encoded) {
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算键（byte[]）：`Base64.getDecoder().decode(requireKey(encoded, "JWT_PUBLIC_KEY"))`。
            byte[] key = Base64.getDecoder().decode(requireKey(encoded, "JWT_PUBLIC_KEY"));
            // 创建结果（RSAPublicKey），初始化参数见当前表达式。
            RSAPublicKey result = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    // 通过 `.generatePublic(new X509EncodedKeySpec(key))` 配置或转换当前链中的结果。
                    .generatePublic(new X509EncodedKeySpec(key));
            // 拒绝不足 2048 位的 RSA 密钥。
            validateSize(result.getModulus().bitLength());
            // 返回 结果，作为当前方法的处理结果。
            return result;
        // 捕获 IllegalArgumentException exception，进入下方统一转换或资源处理逻辑。
        } catch (IllegalArgumentException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw exception;
        // 捕获 Exception exception，进入下方统一转换或资源处理逻辑。
        } catch (Exception exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("JWT_PUBLIC_KEY must be a Base64 X.509 RSA key", exception);
        }
    }

    // 将 Base64 编码的 PKCS#8 RSA 私钥解析为私钥对象，并检查至少 2048 位。
    private RSAPrivateKey privateKey(String encoded) {
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算键（byte[]）：`Base64.getDecoder().decode(requireKey(encoded, "JWT_PRIVATE_KEY"))`。
            byte[] key = Base64.getDecoder().decode(requireKey(encoded, "JWT_PRIVATE_KEY"));
            // 创建结果（RSAPrivateKey），初始化参数见当前表达式。
            RSAPrivateKey result = (RSAPrivateKey) KeyFactory.getInstance("RSA")
                    // 通过 `.generatePrivate(new PKCS8EncodedKeySpec(key))` 配置或转换当前链中的结果。
                    .generatePrivate(new PKCS8EncodedKeySpec(key));
            // 拒绝不足 2048 位的 RSA 密钥。
            validateSize(result.getModulus().bitLength());
            // 返回 结果，作为当前方法的处理结果。
            return result;
        // 捕获 IllegalArgumentException exception，进入下方统一转换或资源处理逻辑。
        } catch (IllegalArgumentException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw exception;
        // 捕获 Exception exception，进入下方统一转换或资源处理逻辑。
        } catch (Exception exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("JWT_PRIVATE_KEY must be a Base64 PKCS#8 RSA key", exception);
        }
    }

    // 检查指定密钥配置非空，去除两端空白后交给后续解码处理。
    private String requireKey(String encoded, String name) {
        // 检查 encoded == null || encoded是空白文本；条件满足时拒绝当前输入或状态。
        if (encoded == null || encoded.isBlank()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException(name + " must be configured");
        }
        // 返回 `encoded.trim()`，作为当前方法的处理结果。
        return encoded.trim();
    }

    // 拒绝不足 2048 位的 RSA 密钥。
    private void validateSize(int bits) {
        // 检查 `bits < 2048`；条件满足时拒绝当前输入或状态。
        if (bits < 2048) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("JWT RSA keys must be at least 2048 bits");
        }
    }

    // 比较 RSA 公私钥模数，拒绝不配对的密钥。
    private void validatePair(RSAPublicKey publicKey, RSAPrivateKey privateKey) {
        // 检查 `!publicKey.getModulus().equals(privateKey.getModulus())`；条件满足时拒绝当前输入或状态。
        if (!publicKey.getModulus().equals(privateKey.getModulus())) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("JWT private and public keys do not match");
        }
    }
}
