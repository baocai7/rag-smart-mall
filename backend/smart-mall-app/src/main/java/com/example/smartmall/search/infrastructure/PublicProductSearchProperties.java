// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入Duration，表达UTC业务时间、日期范围或持续时间。
import java.time.Duration;
// 引入ConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入ConstructorBinding，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/** Keep semantic calls disabled until the real provider and index dimension have been verified. */
// 把对应配置前缀绑定到强类型参数，启动时统一校验。
@ConfigurationProperties(prefix = "smart-mall.search.public-api")
// 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
public record PublicProductSearchProperties(boolean hybridEnabled, int rateMaxRequests,
        // 声明或传递rateWindow（限流窗口长度），保持调用参数与当前业务范围一致。
        Duration rateWindow) {
    // 配置绑定使用此构造器，在启动时统一应用默认值并检查参数范围。
    @ConstructorBinding
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public PublicProductSearchProperties {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (rateMaxRequests < 1 || rateMaxRequests > 10000 || rateWindow == null
                || rateWindow.compareTo(Duration.ofSeconds(1)) < 0
                || rateWindow.compareTo(Duration.ofHours(1)) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Public search rate limit must be positive.");
        }
    }

    // 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
    public PublicProductSearchProperties(boolean hybridEnabled) {
        // 复用完整构造器补齐默认字段，保持旧调用方式与当前模型校验一致。
        this(hybridEnabled, 60, Duration.ofMinutes(1));
    }
}
