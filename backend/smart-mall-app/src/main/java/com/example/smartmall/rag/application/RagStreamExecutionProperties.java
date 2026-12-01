// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.stream")
// 绑定流任务超时、线程池大小和排队容量，并限定资源预算。
public record RagStreamExecutionProperties(Duration timeout, int poolSize, int queueCapacity) {
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public RagStreamExecutionProperties {
        // 根据当前是否提供有效值选择任务截止时长或截止任务引用，保留缺省或降级语义。
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
        // 根据当前是否提供有效值选择后台流生成线程数，保留缺省或降级语义。
        poolSize = poolSize < 1 ? 2 : poolSize;
        // 根据当前是否提供有效值选择流任务的最大排队容量，保留缺省或降级语义。
        queueCapacity = queueCapacity < 1 ? 32 : queueCapacity;
        // 任务超时必须为正且不超过五分钟，线程最多十六个，队列最多一千项。
        if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofMinutes(5)) > 0
                || poolSize > 16 || queueCapacity > 1_000) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException("RAG stream execution settings are outside the allowed range.");
        }
    }
}
