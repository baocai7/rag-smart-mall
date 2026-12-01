// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 BucketExistsArgs：MinIO 私有对象操作与签名参数。
import io.minio.BucketExistsArgs;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 Health：Health 提供的类型或方法支持。
import org.springframework.boot.actuate.health.Health;
// 引入 HealthIndicator：HealthIndicator 提供的类型或方法支持。
import org.springframework.boot.actuate.health.HealthIndicator;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 EnableConfigurationProperties：EnableConfigurationProperties 提供的类型或方法支持。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 Bean：Spring 配置与依赖选择。
import org.springframework.context.annotation.Bean;
// 引入 Configuration：Spring 配置与依赖选择。
import org.springframework.context.annotation.Configuration;

// 声明 Spring 组件装配配置。
@Configuration(proxyBeanMethods = false)
// 启用当前模块配置记录绑定。
@EnableConfigurationProperties(MinioProperties.class)
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
// 根据启用开关创建带有限超时的 MinIO 客户端，并检查配置桶是否可用。
public class MinioConfiguration {

    // 把返回对象注册为 Spring Bean。
    @Bean
    // 从配置构建带连接、读取和写入超时的 MinIO 客户端。
    MinioClient minioClient(MinioProperties properties) {
        // 计算并保存 client（外部服务客户端）：MinioClient.builder()。
        MinioClient client = MinioClient.builder()
                // 指定 MinIO 服务端地址。
                .endpoint(properties.endpoint())
                // 从已注入配置设置 MinIO 认证参数；此处不记录参数值。
                .credentials(properties.accessKey(), properties.secretKey())
                // 完成当前请求参数或 HTTP 响应对象的构造。
                .build();
        // 设置连接、写入和读取的有限 SDK 超时。
        client.setTimeout(properties.connectTimeout().toMillis(), properties.writeTimeout().toMillis(),
                // 传入模块运行配置的对象存储读取超时，供当前对象映射或边界校验使用。
                properties.readTimeout().toMillis());
        // 返回外部服务客户端。
        return client;
    }

    // 把返回对象注册为 Spring Bean。
    @Bean("minioHealthIndicator")
    // 通过配置桶存在性报告存储健康情况。
    HealthIndicator minioHealthIndicator(MinioClient client, MinioProperties properties) {
        // 返回() -> {。
        return () -> {
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 计算并保存 exists（exists）：client.bucketExists(（外部服务客户端）。
                boolean exists = client.bucketExists(
                        // 使用 BucketExistsArgs 的 builder 处理当前参数，结果用于本段通过配置桶存在性报告存储健康情况。
                        BucketExistsArgs.builder().bucket(properties.bucket()).build());
                // 条件 !exists) 决定当前分支。
                if (!exists) {
                    // 返回Health.down()。
                    return Health.down()
                            // 为健康状态附上安全的桶名或故障分类。
                            .withDetail("bucket", properties.bucket())
                            // 为健康状态附上安全的桶名或故障分类。
                            .withDetail("reason", "bucket does not exist")
                            // 完成当前请求参数或 HTTP 响应对象的构造。
                            .build();
                }
                // 返回Health.up().withDetail("bucket", properties.bucket()).build()（私有对象存储桶、模块运行配置）。
                return Health.up().withDetail("bucket", properties.bucket()).build();
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (Exception exception) {
                // 返回Health.down(exception).withDetail("bucket", properties.bucket()).build()（本次捕获的异常、私有对象存储桶、模块运行配置）。
                return Health.down(exception).withDetail("bucket", properties.bucket()).build();
            }
        }
        ;
    }
}
