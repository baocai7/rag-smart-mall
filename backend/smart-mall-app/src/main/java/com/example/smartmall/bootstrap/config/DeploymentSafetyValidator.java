// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 CorsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 SecuritySecretsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
// 引入 MinioProperties，用于项目内模块类型。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 URI，用于URI 或 HTTP 通信。
import java.net.URI;
// 引入 ArrayList，用于集合、空值包装或通用工具。
import java.util.ArrayList;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 集中校验部署资源隔离、必填密钥配置、MinIO 和 HTTPS 来源，汇总所有违规项后阻止不安全启动。
public final class DeploymentSafetyValidator {

    // 定义 DEV_DATABASE 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DEV_DATABASE = "smart_mall";
    // 定义 DEV_BUCKET 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DEV_BUCKET = "smart-mall-dev";

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private DeploymentSafetyValidator() {
    }

    // 累计环境名、资源隔离、密钥配置、MinIO 与跨域来源的违规项，存在任一违规时阻止启动。
    public static void validate(
            // 接收活动部署环境参数（String），供当前方法处理。
            String activeProfile,
            // 接收部署资源参数（DeploymentResourceProperties），供当前方法处理。
            DeploymentResourceProperties resources,
            // 接收安全配置参数（SecuritySecretsProperties），供当前方法处理。
            SecuritySecretsProperties secrets,
            // 接收跨域配置参数（CorsProperties），供当前方法处理。
            CorsProperties cors,
            // 接收对象存储配置参数（MinioProperties），供当前方法处理。
            MinioProperties minio) {
        // 创建违规列表（List<String>），初始化参数见当前表达式。
        List<String> violations = new ArrayList<>();

        // 核对实际配置和预期值；具体参数见本行。
        requireEqual(resources.environmentName(), activeProfile,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.deployment.environment-name", violations);
        // 检查资源已与开发环境隔离；具体参数见本行。
        requireNonDev(resources.databaseName(), DEV_DATABASE,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.deployment.database-name", violations);
        // 检查资源已与开发环境隔离；具体参数见本行。
        requireNonDev(resources.minioBucket(), DEV_BUCKET,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.deployment.minio-bucket", violations);
        // 校验必填文本；具体参数见本行。
        requireText(resources.elasticsearchIndexPrefix(),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.deployment.elasticsearch-index-prefix", violations);
        // 校验必填文本；具体参数见本行。
        requireText(secrets.jwtPrivateKey(), "JWT_PRIVATE_KEY", violations);
        // 校验必填文本；具体参数见本行。
        requireText(secrets.jwtPublicKey(), "JWT_PUBLIC_KEY", violations);
        // 校验必填文本；具体参数见本行。
        requireText(secrets.piiEncryptionKey(), "PII_ENCRYPTION_KEY", violations);
        // 校验必填文本；具体参数见本行。
        requireText(secrets.piiHmacKey(), "PII_HMAC_KEY", violations);

        // 根据 `!minio.enabled() || !minio.isConfigurationComplete()` 决定是否执行此分支。
        if (!minio.enabled() || !minio.isConfigurationComplete()) {
            // 向当前集合加入元素：violations.add("MinIO must be enabled and fully configured")。
            violations.add("MinIO must be enabled and fully configured");
        }
        // 根据 `!resources.minioBucket().equals(minio.bucket())` 决定是否执行此分支。
        if (!resources.minioBucket().equals(minio.bucket())) {
            // 向当前集合加入元素：violations.add("deployment MinIO bucket must match the configured MinIO bucket")。
            violations.add("deployment MinIO bucket must match the configured MinIO bucket");
        }
        // 根据 cors.allowedOrigins()为空 决定是否执行此分支。
        if (cors.allowedOrigins().isEmpty()) {
            // 向当前集合加入元素：violations.add("CORS_ALLOWED_ORIGINS must contain at least one HTTPS origin")。
            violations.add("CORS_ALLOWED_ORIGINS must contain at least one HTTPS origin");
        // 前一条件未满足时进入此分支，按下方逻辑处理剩余情况。
        } else {
            // 通过 `cors.allowedOrigins().forEach(origin -> requireHttpsOrigin(origin, violations))` 完成当前依赖调用或数据转换。
            cors.allowedOrigins().forEach(origin -> requireHttpsOrigin(origin, violations));
        }

        // 检查 !violations为空；条件满足时拒绝当前输入或状态。
        if (!violations.isEmpty()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException(
                    // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                    "Unsafe " + activeProfile + " configuration: " + String.join("; ", violations));
        }
    }

    // 将实际配置与预期配置比较，不一致时加入违规列表。
    private static void requireEqual(
            // 接收实际值参数（String），供当前方法处理。
            String actual,
            // 接收预期值参数（String），供当前方法处理。
            String expected,
            // 接收配置项名称参数（String），供当前方法处理。
            String property,
            // 接收违规列表参数（List<String>），供当前方法处理。
            List<String> violations) {
        // 根据 `!expected.equals(actual)` 决定是否执行此分支。
        if (!expected.equals(actual)) {
            // 向当前集合加入元素：violations.add(property + " must equal " + expected)。
            violations.add(property + " must equal " + expected);
        }
    }

    // 拒绝空配置及与开发环境相同的资源名称，并累计违规项。
    private static void requireNonDev(
            // 接收值参数（String），供当前方法处理。
            String value,
            // 接收devValue参数（String），供当前方法处理。
            String devValue,
            // 接收配置项名称参数（String），供当前方法处理。
            String property,
            // 接收违规列表参数（List<String>），供当前方法处理。
            List<String> violations) {
        // 根据 `!hasText(value) || devValue.equalsIgnoreCase(value.trim())` 决定是否执行此分支。
        if (!hasText(value) || devValue.equalsIgnoreCase(value.trim())) {
            // 向当前集合加入元素：violations.add(property + " must be explicitly isolated from dev")。
            violations.add(property + " must be explicitly isolated from dev");
        }
    }

    // 检查字符串是否具有有效文本，具体失败处理见当前方法实现。
    private static void requireText(String value, String property, List<String> violations) {
        // 根据 `!hasText(value)` 决定是否执行此分支。
        if (!hasText(value)) {
            // 向当前集合加入元素：violations.add(property + " is required")。
            violations.add(property + " is required");
        }
    }

    // 要求来源是带有效主机的 HTTPS 地址，并且不含用户信息、路径、查询串或片段。
    private static void requireHttpsOrigin(String origin, List<String> violations) {
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算URI对象（URI）：`URI.create(origin)`。
            URI uri = URI.create(origin);
            // 根据 `!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || uri.getPa…` 决定是否执行此分支。
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    // 将当前条件作为另一种可接受情况：uri.getHost() == null。
                    || uri.getHost() == null
                    // 将当前条件作为另一种可接受情况：uri.getUserInfo() != null。
                    || uri.getUserInfo() != null
                    // 将当前条件作为另一种可接受情况：uri.getPath() != null && !uri.getPath().isEmpty()。
                    || uri.getPath() != null && !uri.getPath().isEmpty()
                    // 将当前条件作为另一种可接受情况：uri.getQuery() != null。
                    || uri.getQuery() != null
                    // 将当前条件作为另一种可接受情况：uri.getFragment() != null) {。
                    || uri.getFragment() != null) {
                // 向当前集合加入元素：violations.add("CORS origin must be an HTTPS origin without path/query/fragment: " + origin)。
                violations.add("CORS origin must be an HTTPS origin without path/query/fragment: " + origin);
            }
        // 捕获 IllegalArgumentException exception，进入下方统一转换或资源处理逻辑。
        } catch (IllegalArgumentException exception) {
            // 向当前集合加入元素：violations.add("CORS origin is invalid: " + origin)。
            violations.add("CORS origin is invalid: " + origin);
        }
    }

    // 判断字符串既非空值也非纯空白。
    private static boolean hasText(String value) {
        // 返回条件判断结果：value != null && !value是空白文本。
        return value != null && !value.isBlank();
    }
}
