// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入重建开关、批量、轮询、心跳和单批期限。
import com.example.smartmall.search.application.ProductRebuildProperties;
// 引入 ProductRebuildWorkerConfiguration，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ProductRebuildWorkerConfiguration;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入只加载指定配置的轻量 Spring 测试上下文。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
// 校验重建任务默认关闭，启用时使用独立调度器且批大小必须有效。
class ProductRebuildConfigurationTests {
    // 构造 runner：只加载指定配置的轻量 Spring 测试上下文，数据由本用例固定。
    final ApplicationContextRunner runner=new ApplicationContextRunner().withUserConfiguration(ProductRebuildWorkerConfiguration.class);
    // 重建工作者默认停用，但配置对象仍可注入和检查。
    @Test void workerIsOffByDefaultAndPropertiesRemainAvailable(){
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        runner.run(c->{
            // 断言c：上下文启动成功；恰有一个组件 ProductRebuildProperties.class；未注册组件 "productRebuildTaskScheduler"。
            assertThat(c).hasNotFailed().hasSingleBean(ProductRebuildProperties.class).doesNotHaveBean("productRebuildTaskScheduler");
            // 断言执行开关（c.getBean(ProductRebuildProperties.class).enabled()）：为假。
            assertThat(c.getBean(ProductRebuildProperties.class).enabled()).isFalse();});}
    // 显式启用创建独立调度器，批次大小为零则配置启动失败。
    @Test void explicitOptInHasDedicatedSchedulersAndInvalidBatchFails(){
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        runner.withPropertyValues("smart-mall.search.product-rebuild.enabled=true","smart-mall.search.product-rebuild.batch-size=2").run(c->{
            // 断言c：上下文启动成功；已注册组件 "productRebuildTaskScheduler"；已注册组件 "productRebuildHeartbeatScheduler"；已注册组件 "taskScheduler"。
            assertThat(c).hasNotFailed().hasBean("productRebuildTaskScheduler").hasBean("productRebuildHeartbeatScheduler").hasBean("taskScheduler");
            // 断言每批商品上限（c.getBean(ProductRebuildProperties.class).batchSize()）：等于 2。
            assertThat(c.getBean(ProductRebuildProperties.class).batchSize()).isEqualTo(2);});
        // 断言c：上下文启动失败。
        runner.withPropertyValues("smart-mall.search.product-rebuild.batch-size=0").run(c->assertThat(c).hasFailed());}
}
