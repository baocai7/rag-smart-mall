// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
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
@ConditionalOnProperty(prefix="smart-mall.search.product-rebuild",name="enabled",havingValue="true")
// 定时领取待发布商品索引代际，交给发布执行器完成别名切换和数据库对账。
public class ProductPublicationScheduler {
    // 记录固定业务事件、计数与耗时，不写原始搜索文本、向量或底层异常内容。
    private static final Logger LOG=LoggerFactory.getLogger(ProductPublicationScheduler.class);
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductPublicationLeaseService leases;
    // 保存搜索执行线程池，由当前对象后续步骤读取。
    private final ProductPublicationExecutor executor;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 注入ProductPublicationScheduler所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductPublicationScheduler(ProductPublicationLeaseService leases,ProductPublicationExecutor executor,ProductSearchIndexProvisioner indexes){this.leases=leases;
        // 保存搜索执行线程池、索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.executor=executor;
        // 保存索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.indexes=indexes;}
    // 按配置的启动延迟和固定间隔发起下一轮任务扫描。
    @Scheduled(scheduler="productRebuildTaskScheduler",initialDelayString="${smart-mall.search.product-rebuild.initial-delay-ms:10000}",fixedDelayString="${smart-mall.search.product-rebuild.scan-interval-ms:5000}")
    // 本轮定时领取当前命名空间中的后台任务，再交由执行器处理。
    public void poll(){try{leases.claim(indexes.configuredContract().indexPrefix(),"publication-"+UUID.randomUUID()).ifPresent(executor::execute);}catch(RuntimeException unavailable){LOG.warn("product_publication_poll_failed code=PUBLISH_DEPENDENCY_UNAVAILABLE");}}
}
