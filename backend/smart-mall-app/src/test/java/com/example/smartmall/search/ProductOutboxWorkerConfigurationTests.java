// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;

// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入 ProductOutboxWorkerConfiguration，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ProductOutboxWorkerConfiguration;
// 引入 Clock 表达测试日期、UTC 时间或可控期限。
import java.time.Clock;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 Spring 的 EnableConfigurationProperties，核对配置、事务、权限或数据访问行为。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入只加载指定配置的轻量 Spring 测试上下文。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
// 引入 Spring 的 Configuration，核对配置、事务、权限或数据访问行为。
import org.springframework.context.annotation.Configuration;

// 校验 Outbox 默认停用和显式初始化，避免静态配置覆盖持久路由历史。
class ProductOutboxWorkerConfigurationTests {
    // 把 context 设为 Mockito 替身，独立控制Outbox 领取、续租与失败退避服务的返回、故障和调用次数。
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(Properties.class, ProductOutboxWorkerConfiguration.class,
                    ProductOutboxJobExecutor.class, ProductOutboxJobScheduler.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(ProductOutboxLeaseService.class, () -> mock(ProductOutboxLeaseService.class))
            .withBean(ProductOutboxWorkerService.class, () -> mock(ProductOutboxWorkerService.class));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 默认配置不创建 Outbox 调度器、执行器或心跳线程。
    void defaultsDoNotStartOutboxConsumption() {
        // 断言app：上下文启动成功；未注册组件 ProductOutboxJobScheduler.class；未注册组件 ProductOutboxJobExecutor.class；未注册组件 "productOutboxHeartbeatScheduler"。
        context.run(app -> assertThat(app).hasNotFailed().doesNotHaveBean(ProductOutboxJobScheduler.class)
                .doesNotHaveBean(ProductOutboxJobExecutor.class).doesNotHaveBean("productOutboxHeartbeatScheduler"));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 显式启用后注册独立任务和心跳调度器，默认每轮只处理一个任务。
    void optInWiresDedicatedSchedulersAndBindsDefaultBounds() {
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true").run(app -> {
            // 断言app：上下文启动成功；恰有一个组件 ProductOutboxJobScheduler.class；恰有一个组件 ProductOutboxJobExecutor.class；已注册组件 "productOutboxHeartbeatScheduler"；已注册组件 "productOutboxTaskScheduler"；已注册组件 "taskScheduler"；未注册组件 "productSearchIndexInitializer"。
            assertThat(app).hasNotFailed().hasSingleBean(ProductOutboxJobScheduler.class)
                    .hasSingleBean(ProductOutboxJobExecutor.class).hasBean("productOutboxHeartbeatScheduler")
                    .hasBean("productOutboxTaskScheduler").hasBean("taskScheduler").doesNotHaveBean("productSearchIndexInitializer");
            // 断言每轮任务数量（app.getBean(ProductOutboxWorkerProperties.class).jobsPerPoll()）：等于 1。
            assertThat(app.getBean(ProductOutboxWorkerProperties.class).jobsPerPoll()).isEqualTo(1);
        });
    }

    // 显式引导开关只允许无持久路由和历史的新命名空间初始化读别名。
    @Test void explicitBootstrapInitializesOnlyAnUntrackedFreshNamespace(){
        // 把 provisioner 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
        var provisioner=mock(ProductSearchIndexProvisioner.class);
        // 把 routes 设为 Mockito 替身，独立控制索引路由持久化端口的返回、故障和调用次数。
        var routes=mock(ProductIndexRoutingRepository.class);
        // 把 history 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
        var history=mock(ProductRebuildRepository.class);
        // 预设读取部署索引契约返回 new ProductSearchIndexContract("bootstrap-test",1,2)，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{
            // 断言app：上下文启动成功；已注册组件 "productSearchIndexInitializer"。
            assertThat(app).hasNotFailed().hasBean("productSearchIndexInitializer");
            // 手动执行上下文中的读别名引导器，核对只有无持久路由与历史的新命名空间才会初始化。
            app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());
            // 确认发生仅在安全首次引导时初始化读别名。
            verify(provisioner).ensureReadAlias();});
    }
    // 存在持久路由时不能按旧静态版本重新初始化读别名。
    @Test void persistedRouteCannotBeReinitializedFromStaticVersion(){
        // 把 provisioner 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
        var provisioner=mock(ProductSearchIndexProvisioner.class);
        // 把 routes 设为 Mockito 替身，独立控制索引路由持久化端口的返回、故障和调用次数。
        var routes=mock(ProductIndexRoutingRepository.class);
        // 把 history 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
        var history=mock(ProductRebuildRepository.class);
        // 预设读取部署索引契约返回 new ProductSearchIndexContract("bootstrap-test",1,2)，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));
        // 预设读取当前命名空间内的任务返回 Optional.of(new ProductIndexRoute(6,2,null,null,8))，使本例进入指定业务状态。
        when(routes.find("bootstrap-test")).thenReturn(Optional.of(new ProductIndexRoute(6,2,null,null,8)));
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{
            // 手动执行上下文中的读别名引导器，核对只有无持久路由与历史的新命名空间才会初始化。
            app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());
            // 确认没有发生仅在安全首次引导时初始化读别名。
            verify(provisioner,never()).ensureReadAlias();});
    }
    // 路由记录缺失但重建历史仍存在时，也不能误判新命名空间并引导。
    @Test void survivingHistoryAlsoPreventsBootstrapWhenRouteIsMissing(){
        // 把 provisioner 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
        var provisioner=mock(ProductSearchIndexProvisioner.class);
        // 把 routes 设为 Mockito 替身，独立控制索引路由持久化端口的返回、故障和调用次数。
        var routes=mock(ProductIndexRoutingRepository.class);
        // 把 history 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
        var history=mock(ProductRebuildRepository.class);
        // 预设读取部署索引契约返回 new ProductSearchIndexContract("bootstrap-test",1,2)，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new ProductSearchIndexContract("bootstrap-test",1,2));
        // 预设读取有界历史分页返回 List.of(ProductRebuildFixtures.job(0,0,0,10,3))，使本例进入指定业务状态。
        when(history.list("bootstrap-test",null,1)).thenReturn(List.of(ProductRebuildFixtures.job(0,0,0,10,3)));
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .withBean(ProductSearchIndexProvisioner.class,()->provisioner).withBean(ProductIndexRoutingRepository.class,()->routes).withBean(ProductRebuildRepository.class,()->history)
                .run(app->{
            // 手动执行上下文中的读别名引导器，核对只有无持久路由与历史的新命名空间才会初始化。
            app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());
            // 确认没有发生仅在安全首次引导时初始化读别名。
            verify(provisioner,never()).ensureReadAlias();});
    }
    // 显式引导所需依赖缺失时跳过初始化，调度器启动仍保持可用。
    @Test void explicitBootstrapWithMissingPrerequisitesCannotBreakSchedulerStartup(){
        // 以本例显式配置启动轻量上下文，核对调度器注册与属性绑定，不启动实际商品任务服务。
        context.withPropertyValues("smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initialize-read-alias=true")
                .run(app->{
            // 断言app：上下文启动成功。
            assertThat(app).hasNotFailed();
            // 手动执行上下文中的读别名引导器，核对只有无持久路由与历史的新命名空间才会初始化。
            app.getBean("productSearchIndexInitializer",org.springframework.boot.ApplicationRunner.class).run(new org.springframework.boot.DefaultApplicationArguments());});
    }

    // 声明只供本组上下文测试使用的配置类。
    @Configuration(proxyBeanMethods = false)
    // 将待验证的配置属性绑定到轻量测试上下文。
    @EnableConfigurationProperties(ProductOutboxWorkerProperties.class)
    // 提供本组测试专用的配置或辅助实现。
    static class Properties { }
}
