// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入Duration，表达UTC业务时间、日期范围或持续时间。
import java.time.Duration;
// 引入ConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 把对应配置前缀绑定到强类型参数，启动时统一校验。
@ConfigurationProperties(prefix = "smart-mall.search.execution")
// 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
public record ProductSearchExecutionProperties(Duration timeout, Integer workers, Integer queueCapacity) {
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public ProductSearchExecutionProperties {
        // 计算并保存搜索总超时，供当前步骤的后续校验或结果组装使用。
        timeout = timeout == null ? Duration.ofSeconds(4) : timeout;
        // 计算并保存搜索工作线程数，供当前步骤的后续校验或结果组装使用。
        workers = workers == null ? 8 : workers;
        // 计算并保存搜索队列容量，供当前步骤的后续校验或结果组装使用。
        queueCapacity = queueCapacity == null ? 32 : queueCapacity;
        // 核验搜索总超时、搜索工作线程数、搜索队列容量之间的约束，条件不满足时按当前分支拒绝或处理。
        if (timeout.compareTo(Duration.ofMillis(100)) < 0 || timeout.compareTo(Duration.ofSeconds(30)) > 0
                || workers < 2 || workers > 32 || queueCapacity < 0 || queueCapacity > 256) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Invalid product search execution limits.");
        }
    }
}
