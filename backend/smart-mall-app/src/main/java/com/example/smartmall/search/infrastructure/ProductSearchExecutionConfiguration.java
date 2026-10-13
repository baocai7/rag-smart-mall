package com.example.smartmall.search.infrastructure;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ProductSearchExecutionConfiguration {
    @Bean(name = "productSearchExecutor", destroyMethod = "shutdownNow")
    public ExecutorService productSearchExecutor(ProductSearchExecutionProperties properties) {
        var sequence = new AtomicInteger();
        return new ThreadPoolExecutor(properties.workers(), properties.workers(), 0, TimeUnit.MILLISECONDS,
                properties.queueCapacity() == 0 ? new SynchronousQueue<>()
                        : new ArrayBlockingQueue<>(properties.queueCapacity()),
                runnable -> new Thread(runnable, "product-search-" + sequence.incrementAndGet()),
                new ThreadPoolExecutor.AbortPolicy());
    }
}
