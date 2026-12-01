// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;

// 提供当前生效的向量模型请求超时时间。
public interface EmbeddingRequestTimeoutProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    Duration current();
}
