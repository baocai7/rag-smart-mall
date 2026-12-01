// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ProductRebuildProperties，用于绑定商品索引重建开关、批大小、扫描和心跳频率及单批最长运行时间。
import com.example.smartmall.search.application.ProductRebuildProperties;
// 引入*，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.*;
// 引入*，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.*;
// 引入EnableConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入*，声明Spring配置和线程池Bean。
import org.springframework.context.annotation.*;
// 引入ThreadPoolTaskScheduler，提供当前搜索实现需要的ThreadPoolTaskScheduler类型契约。
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

// 声明Spring配置类，集中创建线程池等基础设施。
@Configuration(proxyBeanMethods=false)
// 启用对应worker配置的类型绑定，后台组件使用同一套已校验参数。
@EnableConfigurationProperties(ProductRebuildProperties.class)
// 仅在重建功能开启时配置重建与发布心跳所用的调度线程池。
public class ProductRebuildWorkerConfiguration {
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="productRebuildTaskScheduler")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    // 创建单线程重建扫描调度器，使用独立线程名前缀方便排查。
    ThreadPoolTaskScheduler productRebuildTaskScheduler(){var scheduler=new ThreadPoolTaskScheduler();
        // 固定此调度器的线程数量，使扫描和通用定时任务按既定容量执行。
        scheduler.setPoolSize(1);
        // 为调度线程设置用途前缀，便于日志和线程转储定位后台任务。
        scheduler.setThreadNamePrefix("product-rebuild-");
        // 取消调度后及时移出队列，避免积累已结束任务。
        scheduler.setRemoveOnCancelPolicy(true);return scheduler;}
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="productRebuildHeartbeatScheduler",destroyMethod="shutdownNow")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    // 创建独立单线程心跳调度器，续租不与业务任务争用线程。
    ScheduledExecutorService productRebuildHeartbeatScheduler(){return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("product-rebuild-heartbeat-",0).factory());}
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="taskScheduler")
    // 只有未注册同名基础设施Bean时才提供默认实现，避免覆盖应用已有调度器。
    @ConditionalOnMissingBean(name="taskScheduler")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
    // 只有系统尚无同名调度器时提供通用双线程调度器。
    ThreadPoolTaskScheduler taskScheduler(){var scheduler=new ThreadPoolTaskScheduler();
        // 固定此调度器的线程数量，使扫描和通用定时任务按既定容量执行。
        scheduler.setPoolSize(2);
        // 为调度线程设置用途前缀，便于日志和线程转储定位后台任务。
        scheduler.setThreadNamePrefix("scheduled-task-");return scheduler;}

}
