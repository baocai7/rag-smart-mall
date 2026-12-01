// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 UUID：集合、可选值及数据校验。
import java.util.UUID;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Scheduled：Scheduled 提供的类型或方法支持。
import org.springframework.scheduling.annotation.Scheduled;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
// 按配置轮询领取索引任务，每次领取使用新的 worker 标识并限制单轮处理数量。
public class KnowledgeIndexJobScheduler {
    // 声明或接收 leases：任务领取与续租服务。
    private final KnowledgeIndexJobWorkerService leases;
    // 声明或接收 executor：任务执行器。
    private final KnowledgeIndexJobExecutor executor;
    // 声明或接收 properties：模块运行配置。
    private final KnowledgeIndexWorkerProperties properties;

    // 构造KnowledgeIndexJobScheduler，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobScheduler(KnowledgeIndexJobWorkerService leases,
            // 声明或接收 executor：任务执行器；properties：模块运行配置。
            KnowledgeIndexJobExecutor executor, KnowledgeIndexWorkerProperties properties) {
        // 保存构造依赖：任务领取与续租服务。
        this.leases = leases;
        // 保存构造依赖：任务执行器。
        this.executor = executor;
        // 保存构造依赖：模块运行配置。
        this.properties = properties;
    }

    // 根据配置定期轮询，使用指定调度器执行。
    @Scheduled(scheduler = "knowledgeIndexTaskScheduler",
            // 更新 initialDelayString（initialDelayString）为"${smart-mall.knowledge.index-worker.initial-delay-ms:10000}"。
            initialDelayString = "${smart-mall.knowledge.index-worker.initial-delay-ms:10000}",
            // 更新 fixedDelayString（fixedDelayString）为"${smart-mall.knowledge.index-worker.scan-interval-ms:5000}")（当前数组或字符下标、实际处理索引的线程）。
            fixedDelayString = "${smart-mall.knowledge.index-worker.scan-interval-ms:5000}")
    // 有限次数轮询，每次使用新 worker 标识只领一个任务再处理。
    public void poll() {
        // 本轮最多处理配置数量的索引任务，防止轮询无限占用调度线程。
        for (int i = 0; i < properties.jobsPerPoll(); i++) {
            // 线程已收到取消信号时停止本轮处理。
            if (Thread.currentThread().isInterrupted()) return;
            // Every acquisition has a different owner token, including reclaims by the same JVM.
            // 计算并保存 workerId（本次领取任务的唯一 worker 标识）：随机唯一标识。
            String workerId = "knowledge-" + UUID.randomUUID();
            // 计算并保存 claims（本轮成功领取的任务）：任务领取与续租服务中的本 worker 持有的任务领取凭据。
            var claims = leases.claim(workerId, 1);
            // 根据本轮成功领取的任务判断是否进入本分支（claims.isEmpty()) return;）。
            if (claims.isEmpty()) return;
            // 串联解析、索引验证、读别名和终态提交，整个过程保持可续租监控。
            executor.execute(claims.getFirst(), workerId);
        }
    }
}
