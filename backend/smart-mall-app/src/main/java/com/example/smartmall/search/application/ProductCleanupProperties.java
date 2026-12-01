// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;
// 引入Duration，表达UTC业务时间、日期范围或持续时间。
import java.time.Duration;
// 引入ConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入*，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.bind.*;
// 把对应配置前缀绑定到强类型参数，启动时统一校验。
@ConfigurationProperties(prefix="smart-mall.search.product-cleanup")
// 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
public record ProductCleanupProperties(@DefaultValue("false")boolean enabled,@DefaultValue("5000")long scanIntervalMs,@DefaultValue("10000")long initialDelayMs,@DefaultValue("5000")long heartbeatIntervalMs,@DefaultValue("1m")Duration maxRunTime){
    // 配置绑定使用此构造器，在启动时统一应用默认值并检查参数范围。
    @ConstructorBinding public ProductCleanupProperties{maxRunTime=maxRunTime==null?Duration.ofMinutes(1):maxRunTime;
        // 核验任务扫描间隔毫秒数、启动后首次扫描延迟毫秒数、续租间隔毫秒数、单任务最长运行时间之间的约束，条件不满足时按当前分支拒绝或处理。
        if(scanIntervalMs<1000||initialDelayMs<0||heartbeatIntervalMs<1000||heartbeatIntervalMs>20000||maxRunTime.compareTo(Duration.ofSeconds(5))<0||maxRunTime.compareTo(Duration.ofMinutes(2))>0)throw new IllegalArgumentException("Invalid cleanup worker settings.");}
    // 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
    public ProductCleanupProperties(){this(false,5000,10000,5000,Duration.ofMinutes(1));}
}
