// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
// 引入ConditionalOnProperty，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入Scheduled，提供当前搜索实现需要的Scheduled类型契约。
import org.springframework.scheduling.annotation.Scheduled;
// 引入Component，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Component;

// 注册为Spring组件，供搜索用例复用。
@Component
// 只在对应功能开关明确开启时注册此后台组件。
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
// 定时领取商品增量事件并提交后台执行；worker身份和容量边界用于避免跨实例重复占有任务。
public class ProductOutboxJobScheduler {
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductOutboxLeaseService leases;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ProductOutboxJobExecutor executor;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductOutboxWorkerProperties properties;

    // 注入ProductOutboxJobScheduler所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductOutboxJobScheduler(ProductOutboxLeaseService leases, ProductOutboxJobExecutor executor,
            // 声明或传递properties（当前功能配置），保持调用参数与当前业务范围一致。
            ProductOutboxWorkerProperties properties) {
        // 保存带隔离令牌的任务租约服务，供该对象后续业务步骤使用。
        this.leases = leases;
        // 保存搜索执行线程池，供该对象后续业务步骤使用。
        this.executor = executor;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
    }

    // 按配置的启动延迟和固定间隔发起下一轮任务扫描。
    @Scheduled(scheduler = "productOutboxTaskScheduler",
            // 启动后按配置延迟首次领取，默认10秒，避免初始化尚未完成就执行索引任务。
            initialDelayString = "${smart-mall.search.product-worker.initial-delay-ms:10000}",
            // 上一轮结束后按配置等待再扫描，默认间隔5秒。
            fixedDelayString = "${smart-mall.search.product-worker.scan-interval-ms:5000}")
    // 本轮定时领取当前命名空间中的后台任务，再交由执行器处理。
    public void poll() {
        // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
        for (int i = 0; i < properties.jobsPerPoll() && !Thread.currentThread().isInterrupted(); i++) {
            // 计算并保存租约持有worker标识，供当前步骤的后续校验或结果组装使用。
            String owner = "product-" + UUID.randomUUID();
            // 取得claims：领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
            var claims = leases.claim(owner, 1);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if (claims.isEmpty()) return;
            // 在事务外执行已领取任务，定时续租并监控最长运行时间，结束时停止心跳。
            executor.execute(claims.getFirst(), owner);
        }
    }
}
