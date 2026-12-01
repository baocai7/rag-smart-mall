// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.boot.context.properties.bind.ConstructorBinding;
// 声明配置缺省时采用的受限默认值。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.recovery")
// 绑定恢复任务开关、扫描批次、调度间隔及超时宽限期。
public record RagStreamRecoveryProperties(@DefaultValue("true") boolean enabled,
        @DefaultValue("100") int batchSize, @DefaultValue("30000") long scanIntervalMs,
        @DefaultValue("30000") long initialDelayMs, @DefaultValue("30s") Duration gracePeriod) {

    // 由 Spring 管理此服务或组件，供其他应用流程注入使用。
    @ConstructorBinding
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public RagStreamRecoveryProperties {
        // 根据当前是否提供有效值选择崩溃恢复扫描的额外宽限时间，保留缺省或降级语义。
        gracePeriod = gracePeriod == null ? Duration.ofSeconds(30) : gracePeriod;
        // 限制单次恢复批次、扫描周期、初始延迟和宽限期，避免恢复任务无限扫描。
        if (batchSize < 1 || batchSize > 500 || scanIntervalMs < 1_000 || scanIntervalMs > 300_000
                || initialDelayMs < 0 || gracePeriod.compareTo(Duration.ofSeconds(1)) < 0
                || gracePeriod.compareTo(Duration.ofMinutes(5)) > 0) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException("RAG stream recovery settings are outside supported bounds.");
        }
    }

    // 接收并保存本服务所需依赖；配置对象同时在构造时应用默认值并校验范围。
    public RagStreamRecoveryProperties() {
        // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
        this(true, 100, 30_000, 30_000, Duration.ofSeconds(30));
    }
}
