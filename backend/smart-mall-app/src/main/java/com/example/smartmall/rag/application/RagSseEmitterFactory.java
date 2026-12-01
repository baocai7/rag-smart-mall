// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 将组件注册到 Spring 容器以便依赖注入。
import org.springframework.stereotype.Component;

/** Injectable seam for creating SSE transports and testing the orchestration boundary. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Component
// 提供可注入的 SSE 桥接器创建入口，便于替换传输实现与隔离测试。
public class RagSseEmitterFactory {

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public RagSseEmitterBridge open(Duration timeout) {
        // 按给定超时创建默认不启用回放的 SSE 桥接器。
        return RagSseEmitterBridge.open(timeout);
    }

    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public RagSseEmitterBridge open(Duration timeout, RagSseReplayStore replayStore) {
        // 按给定超时和回放存储创建 SSE 桥接器。
        return RagSseEmitterBridge.open(timeout, replayStore);
    }
}
