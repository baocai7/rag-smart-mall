// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagSseProperties;
// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.ArrayBlockingQueue;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.ExecutorService;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.Executors;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.ScheduledExecutorService;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.ThreadPoolExecutor;
// 引入线程执行、调度、取消或原子状态能力，控制流式任务生命周期。
import java.util.concurrent.TimeUnit;
// 引入配置绑定能力，把配置值映射到受校验的类型。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 Spring 配置和 Bean 注册能力，管理执行线程池生命周期。
import org.springframework.context.annotation.Bean;
// 引入 Spring 配置和 Bean 注册能力，管理执行线程池生命周期。
import org.springframework.context.annotation.Configuration;

// 声明提供受容器管理资源的 Spring 配置类。
@Configuration
// 启用流执行、SSE 与恢复配置的类型绑定。
@EnableConfigurationProperties({RagStreamExecutionProperties.class, RagSseProperties.class,
        // 同时绑定流恢复配置，供后台停滞消息恢复逻辑使用。
        RagStreamRecoveryProperties.class})
// 注册生成工作线程池与定时线程池，使流式任务容量和超时调度由 Spring 统一管理。
public class RagStreamExecutionConfiguration {

    // 注册具名线程池 Bean，容器关闭时调用 shutdownNow 停止线程。
    @Bean(name = "ragStreamExecutor", destroyMethod = "shutdownNow")
    // 按配置创建固定大小且排队有界的生成线程池；队列满时拒绝任务，由调用方处理过载。
    ExecutorService ragStreamExecutor(RagStreamExecutionProperties properties) {
        // 固定线程数限制同时生成数，有界队列限制等待任务量。
        return new ThreadPoolExecutor(properties.poolSize(), properties.poolSize(), 0L,
                // 线程存活时间使用毫秒单位，排队容量读取配置。
                TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(properties.queueCapacity()),
                // 队列饱和时抛出拒绝异常，避免无界堆积任务。
                new ThreadPoolExecutor.AbortPolicy());
    }

    // 注册具名线程池 Bean，容器关闭时调用 shutdownNow 停止线程。
    @Bean(name = "ragStreamScheduler", destroyMethod = "shutdownNow")
    // 创建单线程定时调度器，供生成超时及流连接相关定时任务使用。
    ScheduledExecutorService ragStreamScheduler() {
        // 仅保留一个定时工作线程统一处理调度。
        return Executors.newScheduledThreadPool(1);
    }
}
