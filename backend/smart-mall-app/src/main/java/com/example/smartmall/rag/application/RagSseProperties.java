// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.sse")
// 限定 SSE 回放保留时间、最大事件数以及心跳间隔。
public record RagSseProperties(Duration replayTtl, int replayMaxEvents, Duration heartbeatInterval) {

    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public RagSseProperties {
        // 根据当前是否提供有效值选择短期 SSE 事件保留时长，保留缺省或降级语义。
        replayTtl = replayTtl == null ? Duration.ofMinutes(5) : replayTtl;
        // 根据当前是否提供有效值选择单流允许保留的最大事件数，保留缺省或降级语义。
        replayMaxEvents = replayMaxEvents < 1 ? 200 : replayMaxEvents;
        // 根据当前是否提供有效值选择连接心跳的时间间隔，保留缺省或降级语义。
        heartbeatInterval = heartbeatInterval == null ? Duration.ofSeconds(10) : heartbeatInterval;
        // 回放保留至多五分钟和二百事件，心跳间隔必须为正且不超过一分钟。
        if (replayTtl.isZero() || replayTtl.isNegative() || replayTtl.compareTo(Duration.ofMinutes(5)) > 0
                || replayMaxEvents > 200 || heartbeatInterval.isZero() || heartbeatInterval.isNegative()
                || heartbeatInterval.compareTo(Duration.ofMinutes(1)) > 0) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException("RAG SSE settings are outside the allowed range.");
        }
    }
}
