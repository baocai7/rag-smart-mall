// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;
// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
// 引入*，记录固定业务事件或跨线程传递追踪上下文。
import org.slf4j.*;
// 引入ConditionalOnProperty，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入Scheduled，提供当前搜索实现需要的Scheduled类型契约。
import org.springframework.scheduling.annotation.Scheduled;
// 引入Component，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Component;
// 注册为Spring组件，供搜索用例复用。
@Component
// 只在对应功能开关明确开启时注册此后台组件。
@ConditionalOnProperty(prefix="smart-mall.search.product-cleanup",name="enabled",havingValue="true")
// 定时领取清理任务并交给清理执行器，保持后台执行受独立开关控制。
public class ProductCleanupScheduler {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG=LoggerFactory.getLogger(ProductCleanupScheduler.class);
    // 保存清理任务状态服务或仓储，由当前对象后续步骤读取。
    private final ProductCleanupTaskService tasks;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ProductCleanupExecutor executor;
    // 注入ProductCleanupScheduler所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductCleanupScheduler(ProductCleanupTaskService tasks,ProductCleanupExecutor executor){this.tasks=tasks;
        // 保存搜索执行线程池，供该对象后续业务步骤使用。
        this.executor=executor;}
    // 按配置的启动延迟和固定间隔发起下一轮任务扫描。
    @Scheduled(scheduler="productCleanupTaskScheduler",initialDelayString="${smart-mall.search.product-cleanup.initial-delay-ms:10000}",fixedDelayString="${smart-mall.search.product-cleanup.scan-interval-ms:5000}")
    // 本轮定时领取当前命名空间中的后台任务，再交由执行器处理。
    public void poll(){try{tasks.claim("cleanup-"+UUID.randomUUID()).ifPresent(executor::execute);}catch(RuntimeException e){LOG.warn("product_cleanup_poll_unavailable");}}
}
