// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ArrayBlockingQueue，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ArrayBlockingQueue;
// 引入ExecutorService，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ExecutorService;
// 引入SynchronousQueue，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.SynchronousQueue;
// 引入ThreadPoolExecutor，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.ThreadPoolExecutor;
// 引入TimeUnit，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.TimeUnit;
// 引入AtomicInteger，限制异步执行、等待和续租调度的资源与时间边界。
import java.util.concurrent.atomic.AtomicInteger;
// 引入Bean，声明Spring配置和线程池Bean。
import org.springframework.context.annotation.Bean;
// 引入Configuration，声明Spring配置和线程池Bean。
import org.springframework.context.annotation.Configuration;

// 声明Spring配置类，集中创建线程池等基础设施。
@Configuration(proxyBeanMethods = false)
// 创建有界商品搜索线程池，限制并发和排队容量，容量耗尽时拒绝而不是无限积压。
public class ProductSearchExecutionConfiguration {
    // 注册可注入基础设施Bean；声明的销毁方法在应用关闭时释放线程资源。
    @Bean(name = "productSearchExecutor", destroyMethod = "shutdownNow")
    // 声明或传递properties（当前功能配置），保持调用参数与当前业务范围一致。
    public ExecutorService productSearchExecutor(ProductSearchExecutionProperties properties) {
        // 将AtomicInteger对象作为sequence。
        var sequence = new AtomicInteger();
        // 返回ThreadPoolExecutor对象。
        return new ThreadPoolExecutor(properties.workers(), properties.workers(), 0, TimeUnit.MILLISECONDS,
                // 传递搜索队列容量，用于当前结果组装或下一步核验。
                properties.queueCapacity() == 0 ? new SynchronousQueue<>()
                        : new ArrayBlockingQueue<>(properties.queueCapacity()),
                // 为每个搜索线程使用递增编号名称，方便观察有界线程池的并发工作。
                runnable -> new Thread(runnable, "product-search-" + sequence.incrementAndGet()),
                // 构造此步骤需要的不可变输入或输出，后续字段沿用已校验的业务值。
                new ThreadPoolExecutor.AbortPolicy());
    }
}
