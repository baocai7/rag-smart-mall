// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.guide")
// 限定导购短期状态的有效期和最多追问轮次。
public record GuideStateProperties(Duration stateTtl, Integer maxRounds) {
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public GuideStateProperties {
        // 根据当前是否提供有效值选择导购短期状态有效期，保留缺省或降级语义。
        stateTtl=stateTtl==null?Duration.ofMinutes(30):stateTtl;
        // 根据当前是否提供有效值选择导购最大轮数，保留缺省或降级语义。
        maxRounds=maxRounds==null?5:maxRounds;
        // 状态有效期限定为十秒至一小时，导购最大轮次只能是一至五轮。
        if (stateTtl.compareTo(Duration.ofSeconds(10))<0 || stateTtl.compareTo(Duration.ofHours(1))>0
                || maxRounds<1 || maxRounds>5) throw new IllegalArgumentException("Invalid guide state limits.");
    }
}
