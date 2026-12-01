// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;

// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 KnowledgeIndexWorkerConfiguration：仅在启用索引 worker 时创建轮询线程池和独立心跳线程，避免与通用定时任务相互阻塞。
import com.example.smartmall.knowledge.infrastructure.KnowledgeIndexWorkerConfiguration;
// 引入 KnowledgeIndexReadAliasPort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 EnableConfigurationProperties：EnableConfigurationProperties 提供的类型或方法支持。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 ApplicationContextRunner：Spring Boot 测试与动态配置支持。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
// 引入 Configuration：Spring 配置与依赖选择。
import org.springframework.context.annotation.Configuration;

// 验证仅在启用索引 worker 时创建轮询线程池和独立心跳线程，避免与通用定时任务相互阻塞的正常路径、边界与失败保护。
class KnowledgeIndexWorkerConfigurationTests {
    // 建立 context（构建索引所需的知识源与版本上下文）：ApplicationContextRunner 数据。
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            .withUserConfiguration(Properties.class, KnowledgeIndexWorkerConfiguration.class,
                    // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                    KnowledgeIndexJobExecutor.class, KnowledgeIndexJobScheduler.class)
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(Clock.class, Clock::systemUTC)
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeIndexJobWorkerService.class, () -> mock(KnowledgeIndexJobWorkerService.class))
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeParseWorkerService.class, () -> mock(KnowledgeParseWorkerService.class))
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeEmbeddingWorkerService.class, () -> mock(KnowledgeEmbeddingWorkerService.class))
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeIndexJobStageService.class, () -> mock(KnowledgeIndexJobStageService.class))
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeIndexJobCompletionService.class, () -> mock(KnowledgeIndexJobCompletionService.class))
            // 向测试上下文注册指定模拟依赖，核对开关是否正确装配后台组件。
            .withBean(KnowledgeIndexReadAliasPort.class, () -> mock(KnowledgeIndexReadAliasPort.class));

    // 标记独立业务场景测试。
    @Test
    // 验证后台索引默认关闭，不创建执行器和心跳线程。
    void disabledByDefaultAndDoesNotCreateBackgroundExecutors() {
        // 执行本次清理业务或租约检查回调。
        context.run(app -> {
            // 检查app，下方断言限定预期状态或数据。
            assertThat(app).hasNotFailed().doesNotHaveBean(KnowledgeIndexJobScheduler.class)
                    // 核对配置开关下后台执行器、轮询和心跳组件的实际创建情况。
                    .doesNotHaveBean(KnowledgeIndexJobExecutor.class).doesNotHaveBean("knowledgeIndexHeartbeatScheduler");
        }
        );
    }

    // 标记独立业务场景测试。
    @Test
    // 验证显式开启后台索引后绑定默认参数并创建独立轮询及心跳调度器。
    void optInBindsDefaultsAndWiresDedicatedWorkerAndHeartbeatThreads() {
        // 使用 构建索引所需的知识源与版本上下文 的 withPropertyValues 处理当前参数，结果用于本段业务约束校验。
        context.withPropertyValues("smart-mall.knowledge.index-worker.enabled=true").run(app -> {
            // 检查app，下方断言限定预期状态或数据。
            assertThat(app).hasNotFailed().hasSingleBean(KnowledgeIndexJobScheduler.class)
                    // 核对配置开关下后台执行器、轮询和心跳组件的实际创建情况。
                    .hasSingleBean(KnowledgeIndexJobExecutor.class).hasBean("knowledgeIndexHeartbeatScheduler")
                    // 核对配置开关下后台执行器、轮询和心跳组件的实际创建情况。
                    .hasBean("knowledgeIndexTaskScheduler").hasBean("taskScheduler");
            // 检查app.getBean(KnowledgeIndexWorkerProperties.class).heartbeatIntervalMs()；要求精确等于 20000。
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).heartbeatIntervalMs()).isEqualTo(20000);
            // 检查app.getBean(KnowledgeIndexWorkerProperties.class).jobsPerPoll()；要求精确等于 1。
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).jobsPerPoll()).isEqualTo(1);
        }
        );
    }

    // 声明 Spring 组件装配配置。
    @Configuration(proxyBeanMethods = false)
    // 启用当前模块配置记录绑定。
    @EnableConfigurationProperties(KnowledgeIndexWorkerProperties.class)
    // Properties 的业务数据快照。
    static class Properties {
    }
}
