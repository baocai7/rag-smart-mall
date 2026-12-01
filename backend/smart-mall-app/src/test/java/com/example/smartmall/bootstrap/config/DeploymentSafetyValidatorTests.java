// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 静态引入 assertThatCode，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatCode;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 CorsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 SecuritySecretsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
// 引入 MinioProperties，用于项目内模块类型。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 DeploymentSafetyValidator 的实现、边界和失败处理；下方用例给出具体场景。
class DeploymentSafetyValidatorTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证资源与开发环境隔离的 staging 配置能够通过检查。
    void acceptsIsolatedStagingConfiguration() {
        // 通过 `assertThatCode(() -> DeploymentSafetyValidator.validate(` 完成当前依赖调用或数据转换。
        assertThatCode(() -> DeploymentSafetyValidator.validate(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "staging",
                        // 构造隔离部署资源的合成测试配置。
                        resources("staging", "smart_mall_staging", "smart-mall-staging"),
                        // 构造部署校验使用的合成密钥占位配置，不读取真实秘密。
                        secrets("private", "public", "encryption", "hmac"),
                        // 通过 `new CorsProperties(List.of("https://staging.example.test")),` 完成当前依赖调用或数据转换。
                        new CorsProperties(List.of("https://staging.example.test")),
                        // 构造部署校验使用的对象存储测试配置。
                        minio("smart-mall-staging")))
                // 通过 `.doesNotThrowAnyException()` 配置或转换当前链中的结果。
                .doesNotThrowAnyException();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缺少密钥或复用开发资源的部署配置被拒绝。
    void rejectsMissingSecretsAndDevelopmentResources() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> DeploymentSafetyValidator.validate(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "prod",
                        // 构造隔离部署资源的合成测试配置。
                        resources("prod", "smart_mall", "smart-mall-dev"),
                        // 构造部署校验使用的合成密钥占位配置，不读取真实秘密。
                        secrets("", "", "", ""),
                        // 通过 `new CorsProperties(List.of()),` 完成当前依赖调用或数据转换。
                        new CorsProperties(List.of()),
                        // 构造部署校验使用的对象存储测试配置。
                        minio("smart-mall-dev")))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalStateException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("JWT_PRIVATE_KEY")
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("JWT_PUBLIC_KEY")
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("explicitly isolated from dev")
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("CORS_ALLOWED_ORIGINS");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证非 HTTPS 或带路径的跨域来源被拒绝。
    void rejectsInsecureOrPathBasedCorsOrigins() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> DeploymentSafetyValidator.validate(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "prod",
                        // 构造隔离部署资源的合成测试配置。
                        resources("prod", "smart_mall_prod", "smart-mall-prod"),
                        // 构造部署校验使用的合成密钥占位配置，不读取真实秘密。
                        secrets("private", "public", "encryption", "hmac"),
                        // 通过 `new CorsProperties(List.of("http://example.test", "https://example.test/path")),` 完成当前依赖调用或数据转换。
                        new CorsProperties(List.of("http://example.test", "https://example.test/path")),
                        // 构造部署校验使用的对象存储测试配置。
                        minio("smart-mall-prod")))
                // 断言结果或异常属于指定类型。
                .isInstanceOf(IllegalStateException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessageContaining("HTTPS origin");
    }

    // 构造隔离部署资源的合成测试配置。
    private DeploymentResourceProperties resources(
            // 接收Spring环境配置参数（String），供当前方法处理。
            String environment,
            // 接收database参数（String），供当前方法处理。
            String database,
            // 接收bucket参数（String），供当前方法处理。
            String bucket) {
        // 创建并返回 DeploymentResourceProperties 结果，字段值由当前表达式给出。
        return new DeploymentResourceProperties(environment, database, bucket, environment + "-index");
    }

    // 构造部署校验使用的合成密钥占位配置，不读取真实秘密。
    private SecuritySecretsProperties secrets(
            // 接收RSA私钥参数（String），供当前方法处理。
            String privateKey,
            // 接收RSA公钥参数（String），供当前方法处理。
            String publicKey,
            // 接收encryption参数（String），供当前方法处理。
            String encryption,
            // 接收hmac参数（String），供当前方法处理。
            String hmac) {
        // 创建并返回 SecuritySecretsProperties 结果，字段值由当前表达式给出。
        return new SecuritySecretsProperties(privateKey, publicKey, encryption, hmac);
    }

    // 构造部署校验使用的对象存储测试配置。
    private MinioProperties minio(String bucket) {
        // 创建并返回 MinioProperties 结果，字段值由当前表达式给出。
        return new MinioProperties(true, "https://minio.example.test", "access", "secret", bucket);
    }
}
