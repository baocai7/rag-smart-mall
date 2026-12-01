// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;

// 保存并校验向量模型单次请求的默认超时时间。
public record EmbeddingRequestTimeoutDefaults(Duration requestTimeout) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public EmbeddingRequestTimeoutDefaults {
        // 检查依赖或参数不是 null，避免后续调用出现空指针。
        Objects.requireNonNull(requestTimeout,"requestTimeout");
        // 检查 `requestTimeout.isZero() || requestTimeout.isNegative()`；条件满足时拒绝当前输入或状态。
        if(requestTimeout.isZero() || requestTimeout.isNegative()) throw new IllegalArgumentException("Request timeout must be positive.");
    }
}
