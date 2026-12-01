// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入Duration，表达UTC业务时间、日期范围或持续时间。
import java.time.Duration;
// 引入ConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入DefaultValue，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.bind.DefaultValue;
// 引入ConstructorBinding，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.bind.ConstructorBinding;
// 把对应配置前缀绑定到强类型参数，启动时统一校验。
@ConfigurationProperties(prefix="smart-mall.search.product-rebuild")
// 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
public record ProductRebuildProperties(@DefaultValue("false")boolean enabled,@DefaultValue("5")int batchSize,
        // 声明或传递scanIntervalMs（任务扫描间隔毫秒数）、initialDelayMs（启动后首次扫描延迟毫秒数），保持调用参数与当前业务范围一致。
        @DefaultValue("5000")long scanIntervalMs,@DefaultValue("10000")long initialDelayMs,
        // 声明或传递heartbeatIntervalMs（续租间隔毫秒数）、maxBatchRunTime（单批最长运行时间），保持调用参数与当前业务范围一致。
        @DefaultValue("5000")long heartbeatIntervalMs,@DefaultValue("2m")Duration maxBatchRunTime) {
    // 配置绑定使用此构造器，在启动时统一应用默认值并检查参数范围。
    @ConstructorBinding
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public ProductRebuildProperties {
        // 计算并保存单批最长运行时间，供当前步骤的后续校验或结果组装使用。
        maxBatchRunTime=maxBatchRunTime==null?Duration.ofMinutes(2):maxBatchRunTime;
        // 核验每批处理上限、任务扫描间隔毫秒数、启动后首次扫描延迟毫秒数、续租间隔毫秒数之间的约束，条件不满足时按当前分支拒绝或处理。
        if(batchSize<1||batchSize>20||scanIntervalMs<1000||initialDelayMs<0||heartbeatIntervalMs<1000||heartbeatIntervalMs>20000
                ||maxBatchRunTime.compareTo(Duration.ofSeconds(5))<0||maxBatchRunTime.compareTo(Duration.ofMinutes(5))>0)throw new IllegalArgumentException("Invalid rebuild worker settings.");
    }
    // 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
    public ProductRebuildProperties(){this(false,5,5000,10000,5000,Duration.ofMinutes(2));}
}
