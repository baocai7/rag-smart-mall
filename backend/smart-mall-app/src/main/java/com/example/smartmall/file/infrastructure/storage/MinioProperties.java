// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 AssertTrue：配置或请求字段的校验约束。
import jakarta.validation.constraints.AssertTrue;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 ConfigurationProperties：ConfigurationProperties 提供的类型或方法支持。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入 ConstructorBinding：ConstructorBinding 提供的类型或方法支持。
import org.springframework.boot.context.properties.bind.ConstructorBinding;
// 引入 Validated：Validated 提供的类型或方法支持。
import org.springframework.validation.annotation.Validated;

// 启用配置字段及组合约束校验。
@Validated
// 绑定模块配置前缀下的参数。
@ConfigurationProperties(prefix = "smart-mall.infrastructure.minio")
// 绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
public record MinioProperties(
        // 声明或接收 enabled：是否启用当前组件。
        boolean enabled,
        // 声明或接收 endpoint：对象存储服务地址。
        String endpoint,
        // 声明或接收 accessKey：对象存储访问标识配置。
        String accessKey,
        // 声明或接收 secretKey：对象存储密钥配置。
        String secretKey,
        // 声明或接收 bucket：私有对象存储桶。
        String bucket,
        // 声明或接收 connectTimeout：对象存储连接超时。
        Duration connectTimeout,
        // 声明或接收 writeTimeout：对象存储写入超时。
        Duration writeTimeout,
        // 声明或接收 readTimeout：对象存储读取超时。
        Duration readTimeout) {

    // 通过构造器绑定配置并设置有限默认值。
    @ConstructorBinding
    // 构造MinioProperties，保存依赖或校验数据快照，供后续业务处理使用。
    public MinioProperties {
        // 更新 connectTimeout（对象存储连接超时）为connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout（对象存储连接超时）。
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        // 更新 writeTimeout（对象存储写入超时）为writeTimeout == null ? Duration.ofSeconds(5) : writeTimeout（对象存储写入超时）。
        writeTimeout = writeTimeout == null ? Duration.ofSeconds(5) : writeTimeout;
        // 更新 readTimeout（对象存储读取超时）为readTimeout == null ? Duration.ofSeconds(5) : readTimeout（对象存储读取超时）。
        readTimeout = readTimeout == null ? Duration.ofSeconds(5) : readTimeout;
        // 根据对象存储连接超时判断是否进入本分支（connectTimeout.toMillis() < 1 || writeTimeout.toMillis() < 1 || readTimeout.toMillis() < 1)）。
        if (connectTimeout.toMillis() < 1 || writeTimeout.toMillis() < 1 || readTimeout.toMillis() < 1) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("MinIO timeouts must be at least one millisecond.");
        }
    }

    // 构造MinioProperties，保存依赖或校验数据快照，供后续业务处理使用。
    public MinioProperties(boolean enabled, String endpoint, String accessKey, String secretKey, String bucket) {
        // 复用本类型主构造器，补上默认解析器版本或超时配置。
        this(enabled, endpoint, accessKey, secretKey, bucket, null, null, null);
    }

    // 要求组合配置检查通过，否则阻止不完整配置启动。
    @AssertTrue(message = "endpoint, access-key, secret-key and bucket are required when MinIO is enabled")
    // 未启用时允许空配置，启用时要求服务地址、访问配置和桶均非空。
    public boolean isConfigurationComplete() {
        // 返回!enabled（是否启用当前组件）。
        return !enabled
                // 根据对象存储服务地址判断是否进入本分支（isNotBlank(endpoint)）；此项与上方条件共同决定是否允许继续。
                || isNotBlank(endpoint)
                // 根据对象存储访问标识配置判断是否进入本分支（isNotBlank(accessKey)）；此项与上方条件共同决定是否允许继续。
                && isNotBlank(accessKey)
                // 根据对象存储密钥配置判断是否进入本分支（isNotBlank(secretKey)）；此项与上方条件共同决定是否允许继续。
                && isNotBlank(secretKey)
                // 根据私有对象存储桶判断是否进入本分支（isNotBlank(bucket);）；此项与上方条件共同决定是否允许继续。
                && isNotBlank(bucket);
    }

    // 判断必需文本是否为非空白值。
    private static boolean isNotBlank(String value) {
        // 返回空内容检查（value != null && !value.isBlank()）。
        return value != null && !value.isBlank();
    }
}
