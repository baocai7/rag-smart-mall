// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.concurrency")
// 绑定用户流、游客流和模型调用的并发上限，零值使用受限默认值。
public record RagConcurrencyProperties(int maxUserStreams, int maxGuestStreams, int maxModelCalls) {

    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public RagConcurrencyProperties {
        // 读取每位登录用户的最大并发流数，作为本轮后续校验和返回的依据。
        maxUserStreams = configuredOrDefault(maxUserStreams, 1, 64, "maxUserStreams");
        // 读取每位游客的最大并发流数，作为本轮后续校验和返回的依据。
        maxGuestStreams = configuredOrDefault(maxGuestStreams, 1, 64, "maxGuestStreams");
        // 读取整个应用的最大并发模型调用数，作为本轮后续校验和返回的依据。
        maxModelCalls = configuredOrDefault(maxModelCalls, 2, 128, "maxModelCalls");
    }

    // 零值采用默认值，再验证资源上限，防止不受限并发配置。
    private static int configuredOrDefault(int value, int defaultValue, int maximum, String name) {
        // 根据当前是否提供有效值选择应用默认值后的配置数值，保留缺省或降级语义。
        int resolved = value == 0 ? defaultValue : value;
        // 实际并发上限必须为正，且不能超过对应的运行资源上界。
        if (resolved < 1 || resolved > maximum) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException(name + " must be between 1 and " + maximum + ".");
        }
        // 返回应用默认值后的配置数值。
        return resolved;
    }
}
