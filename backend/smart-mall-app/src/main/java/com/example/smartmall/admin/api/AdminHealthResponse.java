// 声明Health所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 OffsetDateTime：处理业务时间、时区及有效期。
import java.time.OffsetDateTime;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;

// 通过构造器接收Health所需依赖，并保存供后续业务调用。
public record AdminHealthResponse(
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收组件状态集合，供本方法或记录组件使用。
        Map<String, ComponentStatus> components,
        // 接收模型配置状态映射，供本方法或记录组件使用。
        Map<String, ModelStatus> models,
        // 接收queues，供本方法或记录组件使用。
        List<QueueStatus> queues,
        // 接收failedTasks，供本方法或记录组件使用。
        List<FailedTask> failedTasks,
        // 接收本次健康检查时间，供本方法或记录组件使用。
        OffsetDateTime checkedAt) {

    // 以不可变记录承载Health的 ComponentStatus，供层间传递或形成快照。
    public record ComponentStatus(String status) {
    }

    // 以不可变记录承载Health的 ModelStatus，供层间传递或形成快照。
    public record ModelStatus(String status, String modelName, Integer dimensions) {
    }

    // 以不可变记录承载Health的 QueueStatus，供层间传递或形成快照。
    public record QueueStatus(String name, long pending, long failed) {
    }

    // 以不可变记录承载Health的 FailedTask，供层间传递或形成快照。
    public record FailedTask(
            // 接收记录 ID，供本方法或记录组件使用。
            String id,
            // 接收type，供本方法或记录组件使用。
            String type,
            // 接收目标记录，供本方法或记录组件使用。
            String target,
            // 接收error，供本方法或记录组件使用。
            String error,
            // 接收已重试次数，供本方法或记录组件使用。
            int retries,
            // 接收最近失败时间，供本方法或记录组件使用。
            LocalDateTime failedAt) {
    }
}
