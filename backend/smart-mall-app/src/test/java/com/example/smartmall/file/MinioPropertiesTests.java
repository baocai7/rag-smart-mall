// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Map：集合、可选值及数据校验。
import java.util.Map;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 Bindable：Bindable 提供的类型或方法支持。
import org.springframework.boot.context.properties.bind.Bindable;
// 引入 Binder：Binder 提供的类型或方法支持。
import org.springframework.boot.context.properties.bind.Binder;
// 引入 MapConfigurationPropertySource：MapConfigurationPropertySource 提供的类型或方法支持。
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

// 验证绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段的正常路径、边界与失败保护。
class MinioPropertiesTests {

    // 标记独立业务场景测试。
    @Test
    // 验证既有 MinIO 配置兼容有限默认超时，并允许显式覆盖超时。
    void existingConfigurationBindsWithFiniteDefaultsAndAllowsOverrides() {
        // 计算并保存 defaults（defaults）：bind(Map.of("smart-mall.infrastructure.minio.enabled", "false"))（测试 MinIO 容器、是否启用当前组件）。
        var defaults = bind(Map.of("smart-mall.infrastructure.minio.enabled", "false"));
        // 检查defaults的对象存储连接超时；要求精确等于 Duration.ofSeconds(2)。
        assertThat(defaults.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        // 检查defaults的对象存储写入超时；要求精确等于 Duration.ofSeconds(5)。
        assertThat(defaults.writeTimeout()).isEqualTo(Duration.ofSeconds(5));
        // 检查defaults的对象存储读取超时；要求精确等于 Duration.ofSeconds(5)。
        assertThat(defaults.readTimeout()).isEqualTo(Duration.ofSeconds(5));

        // 计算并保存 custom（custom）：bind(Map.of(。
        var custom = bind(Map.of(
                // 为当前构造或调用提供测试 MinIO 容器、执行超时约束。
                "smart-mall.infrastructure.minio.connect-timeout", "300ms",
                // 为当前构造或调用提供测试 MinIO 容器、搜索索引写入与校验结果、执行超时约束。
                "smart-mall.infrastructure.minio.write-timeout", "2s",
                // 为当前构造或调用提供测试 MinIO 容器、本次实际读取的字节数、执行超时约束。
                "smart-mall.infrastructure.minio.read-timeout", "1s"));
        // 检查custom的对象存储连接超时；要求精确等于 Duration.ofMillis(300)。
        assertThat(custom.connectTimeout()).isEqualTo(Duration.ofMillis(300));
        // 检查custom的对象存储写入超时；要求精确等于 Duration.ofSeconds(2)。
        assertThat(custom.writeTimeout()).isEqualTo(Duration.ofSeconds(2));
        // 检查custom的对象存储读取超时；要求精确等于 Duration.ofSeconds(1)。
        assertThat(custom.readTimeout()).isEqualTo(Duration.ofSeconds(1));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsZeroNegativeAndSubMillisecondTimeouts：非法输入或不允许的状态不会进入后续写入。
    void rejectsZeroNegativeAndSubMillisecondTimeouts() {
        // 逐项处理String 数据，当前项为 timeout（执行超时约束）。
        for (String timeout : new String[] {"0s", "-1s", "1ns"}) {
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(() -> bind(Map.of(
                    // 为当前构造或调用提供测试 MinIO 容器、本次实际读取的字节数、执行超时约束。
                    "smart-mall.infrastructure.minio.read-timeout", timeout)))
                    // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                    .hasRootCauseInstanceOf(IllegalArgumentException.class)
                    // 核对配置绑定失败包含有限超时约束的固定提示。
                    .hasStackTraceContaining("MinIO timeouts must be at least one millisecond.");
        }
    }

    // 在最小 Spring 上下文中绑定 MinIO 配置，检查默认值和约束。
    private MinioProperties bind(Map<String, String> values) {
        // 返回Binder 数据。
        return new Binder(new MapConfigurationPropertySource(values))
                // 使用 Bindable 的 of 处理当前参数，结果用于本段业务约束校验。
                .bind("smart-mall.infrastructure.minio", Bindable.of(MinioProperties.class)).get();
    }
}
