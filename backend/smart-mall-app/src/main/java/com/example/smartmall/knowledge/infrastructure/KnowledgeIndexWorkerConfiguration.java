// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 Executors：线程调度、心跳与并发控制。
import java.util.concurrent.Executors;
// 引入 ScheduledExecutorService：线程调度、心跳与并发控制。
import java.util.concurrent.ScheduledExecutorService;
// 引入 ConditionalOnMissingBean：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Bean：Spring 配置与依赖选择。
import org.springframework.context.annotation.Bean;
// 引入 Configuration：Spring 配置与依赖选择。
import org.springframework.context.annotation.Configuration;
// 引入 ThreadPoolTaskScheduler：ThreadPoolTaskScheduler 提供的类型或方法支持。
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

// 声明 Spring 组件装配配置。
@Configuration
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
// 仅在启用索引 worker 时创建轮询线程池和独立心跳线程，避免与通用定时任务相互阻塞。
public class KnowledgeIndexWorkerConfiguration {
    // 把返回对象注册为 Spring Bean。
    @Bean(name = "knowledgeIndexTaskScheduler")
    // 创建单线程知识索引轮询调度器。
    ThreadPoolTaskScheduler knowledgeIndexTaskScheduler() {
        // 建立 scheduler（专用定时任务调度器）：ThreadPoolTaskScheduler 数据。
        var scheduler = new ThreadPoolTaskScheduler();
        // 设置调度线程数，隔离轮询和通用定时任务。
        scheduler.setPoolSize(1);
        // 设置可辨识线程名前缀，便于排查调度与心跳问题。
        scheduler.setThreadNamePrefix("knowledge-index-");
        // 取消任务后从队列移除，避免长期保留已取消任务。
        scheduler.setRemoveOnCancelPolicy(true);
        // 返回专用定时任务调度器。
        return scheduler;
    }

    // 把返回对象注册为 Spring Bean。
    @Bean(name = "taskScheduler")
    // 已有同名或同类 Bean 时不重复创建。
    @ConditionalOnMissingBean(name = "taskScheduler")
    // 缺少默认调度器时创建通用两线程调度器。
    ThreadPoolTaskScheduler taskScheduler() {
        // 建立 scheduler（专用定时任务调度器）：ThreadPoolTaskScheduler 数据。
        var scheduler = new ThreadPoolTaskScheduler();
        // 设置调度线程数，隔离轮询和通用定时任务。
        scheduler.setPoolSize(2);
        // 设置可辨识线程名前缀，便于排查调度与心跳问题。
        scheduler.setThreadNamePrefix("scheduled-task-");
        // 返回专用定时任务调度器。
        return scheduler;
    }

    // 把返回对象注册为 Spring Bean。
    @Bean(name = "knowledgeIndexHeartbeatScheduler", destroyMethod = "shutdownNow")
    // 创建独立守护心跳线程，避免索引耗时阻塞续租。
    ScheduledExecutorService knowledgeIndexHeartbeatScheduler() {
        // 返回Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()。
        return Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform()
                // 将心跳线程设为具名守护线程，避免阻止进程退出。
                .daemon().name("knowledge-index-heartbeat-", 0).factory());
    }
}
