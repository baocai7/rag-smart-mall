// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入清理执行开关、轮询、心跳和运行时限。
import com.example.smartmall.search.application.ProductCleanupProperties;
// 引入 ProductCleanupWorkerConfiguration，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ProductCleanupWorkerConfiguration;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入只加载指定配置的轻量 Spring 测试上下文。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 校验清理执行器默认关闭、显式启用的调度器及运行时间边界。
class ProductCleanupConfigurationTests{
 // 构造 context：只加载指定配置的轻量 Spring 测试上下文，数据由本用例固定。
 final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(ProductCleanupWorkerConfiguration.class);
 // 清理默认不开启，显式启用后才注册独立任务与心跳调度器。
 @Test void executionDefaultsOffAndOptInWiresDedicatedSchedulers(){
        // 断言app：上下文启动成功；未注册组件 "productCleanupTaskScheduler"。
        context.run(app->assertThat(app).hasNotFailed().doesNotHaveBean("productCleanupTaskScheduler"));
        // 断言app：上下文启动成功；已注册组件 "productCleanupTaskScheduler"；已注册组件 "productCleanupHeartbeatScheduler"；已注册组件 "taskScheduler"。
        context.withPropertyValues("smart-mall.search.product-cleanup.enabled=true").run(app->assertThat(app).hasNotFailed().hasBean("productCleanupTaskScheduler").hasBean("productCleanupHeartbeatScheduler").hasBean("taskScheduler"));}
 // 心跳间隔与单批运行时限必须满足配置安全边界。
 @Test void invalidHeartbeatOrRuntimeBoundsAreRejected(){
        // 断言构造清理执行开关、轮询、心跳和运行时限会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductCleanupProperties(true,1000,0,21000,Duration.ofSeconds(5))).isInstanceOf(IllegalArgumentException.class);
        // 断言构造清理执行开关、轮询、心跳和运行时限会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductCleanupProperties(true,1000,0,1000,Duration.ofSeconds(3))).isInstanceOf(IllegalArgumentException.class);}
}
