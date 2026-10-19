package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({RagStreamExecutionProperties.class, RagSseProperties.class,
        RagStreamRecoveryProperties.class})
public class RagStreamExecutionConfiguration {

    @Bean(name = "ragStreamExecutor", destroyMethod = "shutdownNow")
    ExecutorService ragStreamExecutor(RagStreamExecutionProperties properties) {
        return new ThreadPoolExecutor(properties.poolSize(), properties.poolSize(), 0L,
                TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(properties.queueCapacity()),
                new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(name = "ragStreamScheduler", destroyMethod = "shutdownNow")
    ScheduledExecutorService ragStreamScheduler() {
        return Executors.newScheduledThreadPool(1);
    }
}
