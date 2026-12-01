// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入Executors，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.Executors;
// 引入ScheduledExecutorService，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ScheduledExecutorService;
// 引入ConditionalOnMissingBean，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
// 引入ConditionalOnProperty，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入*，声明Spring配置和线程池Bean。
import org.springframework.context.annotation.*;
// 引入ThreadPoolTaskScheduler，提供当前搜索实现需要的ThreadPoolTaskScheduler类型契约。
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

// 声明Spring配置类，集中创建线程池等基础设施。
@Configuration
// 只在对应功能开关明确开启时注册此后台组件。
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
// 配置增量worker的定时调度、执行线程池和独立心跳线程池，避免任务执行阻塞续租。
public class ProductOutboxWorkerConfiguration {
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name = "productOutboxTaskScheduler")
    // 创建单线程商品事件扫描调度器，取消任务及时从调度队列移除。
    ThreadPoolTaskScheduler productOutboxTaskScheduler() {
        // 创建当前用途的定时调度器，后续显式配置线程数与名称。
        var scheduler = new ThreadPoolTaskScheduler();
        // 固定此调度器的线程数量，使扫描和通用定时任务按既定容量执行。
        scheduler.setPoolSize(1);
        // 为调度线程设置用途前缀，便于日志和线程转储定位后台任务。
        scheduler.setThreadNamePrefix("product-outbox-");
        // 取消调度后及时移出队列，避免积累已结束任务。
        scheduler.setRemoveOnCancelPolicy(true);
        // 返回后台调度线程池。
        return scheduler;
    }

    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name = "taskScheduler")
    // 只有未注册同名基础设施Bean时才提供默认实现，避免覆盖应用已有调度器。
    @ConditionalOnMissingBean(name = "taskScheduler")
    // 只有系统尚无同名调度器时提供通用双线程调度器。
    ThreadPoolTaskScheduler taskScheduler() {
        // 创建当前用途的定时调度器，后续显式配置线程数与名称。
        var scheduler = new ThreadPoolTaskScheduler();
        // 固定此调度器的线程数量，使扫描和通用定时任务按既定容量执行。
        scheduler.setPoolSize(2);
        // 为调度线程设置用途前缀，便于日志和线程转储定位后台任务。
        scheduler.setThreadNamePrefix("scheduled-task-");
        // 返回后台调度线程池。
        return scheduler;
    }

    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name = "productOutboxHeartbeatScheduler", destroyMethod = "shutdownNow")
    // 创建独立单线程daemon心跳池，防止worker网络调用阻塞续租。
    ScheduledExecutorService productOutboxHeartbeatScheduler() {
        // 创建独立单线程心跳调度器，续租不与业务任务争用线程。
        return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
                // 心跳线程使用daemon和明确用途名称，应用关闭不因该线程继续等待。
                .daemon().name("product-outbox-heartbeat-", 0).factory());
    }

    /** Optional single-deployment bootstrap; never use static configuration to recover persisted generations. */
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean
    // 只在对应功能开关明确开启时注册此后台组件。
    @ConditionalOnProperty(prefix="smart-mall.search.product-worker",name="initialize-read-alias",havingValue="true")
    // 仅在显式开启初始化且没有持久化路由/重建历史时建立初始读别名。
    org.springframework.boot.ApplicationRunner productSearchIndexInitializer(
            // 按需取得可选索引管理、路由或历史仓储Bean，初始化只在依赖完整时运行。
            org.springframework.beans.factory.ObjectProvider<ProductSearchIndexProvisioner> provisioners,
            // 声明或传递routes（商品代际路由服务），保持调用参数与当前业务范围一致。
            org.springframework.beans.factory.ObjectProvider<com.example.smartmall.search.domain.ProductIndexRoutingRepository> routes,
            // 按需取得可选索引管理、路由或历史仓储Bean，初始化只在依赖完整时运行。
            org.springframework.beans.factory.ObjectProvider<com.example.smartmall.search.domain.ProductRebuildRepository> rebuilds) {
        // 注册应用启动时执行的可选索引初始化步骤。
        return args -> {
            // 计算并保存物理索引和读别名管理服务，供当前步骤的后续校验或结果组装使用。
            var provisioner=provisioners.getIfAvailable();var route=routes.getIfAvailable();
            // 计算并保存商品重建历史仓储，供当前步骤的后续校验或结果组装使用。
            var history=rebuilds.getIfAvailable();
            // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
            if(provisioner==null||route==null||history==null)return;
            // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
            try {
                // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
                String namespace=provisioner.configuredContract().indexPrefix();
                // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
                if(route.find(namespace).isPresent()||!history.list(namespace,null,1).isEmpty())return;
                // 检查或建立读别名，使经过验证的物理索引成为可读入口。
                provisioner.ensureReadAlias();
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            } catch (RuntimeException e) {
                // Upstream bodies and SQL details must not be emitted by bootstrap diagnostics.
                // 取得初始化日志入口；只输出固定先决条件提示，不打印上游响应或SQL详情。
                org.slf4j.LoggerFactory.getLogger(ProductOutboxWorkerConfiguration.class)
                        .warn("product_index_bootstrap_unavailable; verify deployment prerequisites");
            }
        };
    }
}
