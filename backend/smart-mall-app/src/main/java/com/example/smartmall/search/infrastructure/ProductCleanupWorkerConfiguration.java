// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;
// 引入ProductCleanupProperties，用于绑定清理worker开关、扫描间隔、心跳间隔和最长运行时间。
import com.example.smartmall.search.application.ProductCleanupProperties;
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
@EnableConfigurationProperties(ProductCleanupProperties.class)
// 仅在清理开关开启时创建清理心跳调度线程池，并注册应用关闭时的资源释放方式。
public class ProductCleanupWorkerConfiguration {
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="productCleanupTaskScheduler")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    // 传递后台调度线程池，用于当前结果组装或下一步核验。
    ThreadPoolTaskScheduler scheduler(){var s=new ThreadPoolTaskScheduler();s.setPoolSize(1);s.setThreadNamePrefix("product-cleanup-");s.setRemoveOnCancelPolicy(true);return s;}
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="productCleanupHeartbeatScheduler",destroyMethod="shutdownNow")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    // 创建独立单线程心跳调度器，续租不与业务任务争用线程。
    ScheduledExecutorService heartbeat(){return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("product-cleanup-heartbeat-",0).factory());}
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name="taskScheduler")
    // 只有未注册同名基础设施Bean时才提供默认实现，避免覆盖应用已有调度器。
    @ConditionalOnMissingBean(name="taskScheduler")
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
    // 提供未配置通用调度器时使用的双线程定时任务调度器。
    ThreadPoolTaskScheduler fallback(){var s=new ThreadPoolTaskScheduler();s.setPoolSize(2);s.setThreadNamePrefix("scheduled-task-");return s;}
}
