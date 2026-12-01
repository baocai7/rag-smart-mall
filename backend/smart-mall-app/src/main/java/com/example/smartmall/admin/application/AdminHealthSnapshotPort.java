// 声明HealthSnapshot所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 定义HealthSnapshot端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AdminHealthSnapshotPort {

    // 核实当前数据库授权是否允许读取。
    boolean mayRead(long actorId);

    // 读取HealthSnapshot快照。
    AdminHealthSnapshot snapshot();

    /** Optional operational queue data; lightweight test adapters may omit it. */
    // 为 default AdminTaskSnapshot taskSnapshot() { 返回此分支定义的权限、路由、状态或有效性判定。
    default AdminTaskSnapshot taskSnapshot() {
        // 构造并返回TaskSnapshot对象，字段按下方实参组织。
        return new AdminTaskSnapshot(List.of(), List.of());
    }

    // 以不可变记录承载管理端组件健康与失败任务快照，供层间传递或形成快照。
    record AdminHealthSnapshot(
            // 接收状态编码，供本方法或记录组件使用。
            String status,
            // 接收组件状态集合，供本方法或记录组件使用。
            Map<String, String> components,
            // 接收模型配置状态映射，供本方法或记录组件使用。
            Map<String, ModelSnapshot> models) {
    }

    // 以不可变记录承载HealthSnapshot的 ModelSnapshot，供层间传递或形成快照。
    record ModelSnapshot(String status, String modelName, Integer dimensions) {
    }

    // 以不可变记录承载HealthSnapshot的 AdminTaskSnapshot，供层间传递或形成快照。
    record AdminTaskSnapshot(List<QueueSnapshot> queues, List<FailedTaskSnapshot> failedTasks) {
    }

    // 以不可变记录承载HealthSnapshot的 QueueSnapshot，供层间传递或形成快照。
    record QueueSnapshot(String name, long pending, long failed) {
    }

    // 以不可变记录承载HealthSnapshot的 FailedTaskSnapshot，供层间传递或形成快照。
    record FailedTaskSnapshot(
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
