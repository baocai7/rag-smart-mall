// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 KnowledgeIndexWorkerConfiguration，用于项目内模块类型。
import com.example.smartmall.knowledge.infrastructure.KnowledgeIndexWorkerConfiguration;
// 引入 ProductOutboxWorkerConfiguration，用于项目内模块类型。
import com.example.smartmall.search.infrastructure.ProductOutboxWorkerConfiguration;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// 验证 WorkerSchedulingConfiguration 的实现、边界和失败处理；下方用例给出具体场景。
class WorkerSchedulingConfigurationTests {
    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证商品与知识工作器可以同时启用而不发生调度配置冲突。
    void productAndKnowledgeWorkersCanBeEnabledTogether() {
        // 通过 `new ApplicationContextRunner().withUserConfiguration(` 完成当前依赖调用或数据转换。
        new ApplicationContextRunner().withUserConfiguration(
                // 补充当前注解或调用需要的 Java 类型，具体处理范围由这些类型限定。
                ProductOutboxWorkerConfiguration.class, KnowledgeIndexWorkerConfiguration.class)
                // 为本次上下文测试指定配置覆盖值。
                .withPropertyValues("smart-mall.search.product-worker.enabled=true",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "smart-mall.knowledge.index-worker.enabled=true")
                // 开始校验实际结果 app).hasNotFailed().hasBean("taskScheduler")，后续链式断言给出期望。
                .run(app -> assertThat(app).hasNotFailed().hasBean("taskScheduler")
                        // 通过 `.hasBean("knowledgeIndexTaskScheduler").hasBean("productOutboxTaskScheduler"))` 配置或转换当前链中的结果。
                        .hasBean("knowledgeIndexTaskScheduler").hasBean("productOutboxTaskScheduler"));
    }
}
