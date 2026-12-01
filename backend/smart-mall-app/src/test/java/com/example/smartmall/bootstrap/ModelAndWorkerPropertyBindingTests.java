// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 ModelCallBudgetProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.model.ModelCallBudgetProperties;
// 引入 EmbeddingProperties，用于项目内模块类型。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 KnowledgeIndexWorkerProperties，用于项目内模块类型。
import com.example.smartmall.knowledge.application.KnowledgeIndexWorkerProperties;
// 引入 ChatProperties，用于项目内模块类型。
import com.example.smartmall.rag.infrastructure.ChatProperties;
// 引入 RagStreamRecoveryProperties，用于项目内模块类型。
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
// 引入 ProductOutboxWorkerProperties，用于项目内模块类型。
import com.example.smartmall.search.application.ProductOutboxWorkerProperties;
// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 EnableConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
// 引入 ConfigDataApplicationContextInitializer，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;

/** Exercises Spring binding, rather than directly constructing records and bypassing the binder. */
// 验证 ModelAndWorkerPropertyBinding 的实现、边界和失败处理；下方用例给出具体场景。
class ModelAndWorkerPropertyBindingTests {
    // 初始化应用上下文（ApplicationContextRunner），保存当前对象需要的状态。
    final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(Properties.class);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证模型提供方未配置时不会被误判为可用，工作器默认保持关闭。
    void absentProvidersStayUnconfiguredAndWorkersStayDisabledWithSafeDefaults() {
        // 通过 `context.run(app -> {` 完成当前依赖调用或数据转换。
        context.run(app -> {
            // 开始校验实际结果 app).hasNotFailed()，后续链式断言给出期望。
            assertThat(app).hasNotFailed();
            // 开始校验实际结果 app.getBean(ChatProperties.class).configured()).isFalse()，后续链式断言给出期望。
            assertThat(app.getBean(ChatProperties.class).configured()).isFalse();
            // 开始校验实际结果 app.getBean(ChatProperties.class).maxTokens()).isEqualTo(1024)，后续链式断言给出期望。
            assertThat(app.getBean(ChatProperties.class).maxTokens()).isEqualTo(1024);
            // 开始校验实际结果 app.getBean(EmbeddingProperties.class).configured()).isFalse()，后续链式断言给出期望。
            assertThat(app.getBean(EmbeddingProperties.class).configured()).isFalse();
            // 开始校验实际结果 app.getBean(EmbeddingProperties.class).maxBatchSize()).isEqualTo(10)，后续链式断言给出期望。
            assertThat(app.getBean(EmbeddingProperties.class).maxBatchSize()).isEqualTo(10);
            // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).chatCalls()).isEqualTo(200)，后续链式断言给出期望。
            assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isEqualTo(200);
            // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(1000)，后续链式断言给出期望。
            assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(1000);
            // 开始校验实际结果 app.getBean(KnowledgeIndexWorkerProperties.class).enabled()).isFalse()，后续链式断言给出期望。
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).enabled()).isFalse();
            // 开始校验实际结果 app.getBean(ProductOutboxWorkerProperties.class).enabled()).isFalse()，后续链式断言给出期望。
            assertThat(app.getBean(ProductOutboxWorkerProperties.class).enabled()).isFalse();
            // 开始校验实际结果 app.getBean(RagStreamRecoveryProperties.class).enabled()).isTrue()，后续链式断言给出期望。
            assertThat(app.getBean(RagStreamRecoveryProperties.class).enabled()).isTrue();
            // 开始校验实际结果 app.getBean(RagStreamRecoveryProperties.class).gracePeriod()).isEqualTo(Duration.ofSeconds(30))，后续链式断言给出期望。
            assertThat(app.getBean(RagStreamRecoveryProperties.class).gracePeriod()).isEqualTo(Duration.ofSeconds(30));
        });
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证真实 Spring 组件接收到模型配置，并保留显式为零的重试和额度值。
    void actualSpringBeansReceiveProviderSettingsAndExplicitZeroRetryAndBudget() {
        // 为本次上下文测试指定配置覆盖值。
        context.withPropertyValues(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.embedding.base-url=https://synthetic.invalid/compatible-mode/v1",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.model-name=text-embedding-v4",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.embedding.dimensions=1024", "smart-mall.embedding.request-timeout=3s",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.embedding.max-batch-size=32", "smart-mall.embedding.max-retries=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.chat.base-url=https://synthetic.invalid/v1", "smart-mall.chat.api-key=synthetic-chat",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.chat.model-name=synthetic-chat-model", "smart-mall.chat.max-retries=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.chat.max-tokens=333", "smart-mall.chat.temperature=0.4",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.model.daily-budget.chat-calls=0", "smart-mall.model.daily-budget.embedding-calls=7")
                // 运行当前配置的上下文测试，并在回调中检查启动或绑定结果。
                .run(app -> {
                    // 开始校验实际结果 app).hasNotFailed()，后续链式断言给出期望。
                    assertThat(app).hasNotFailed();
                    // 计算向量（var）：`app.getBean(EmbeddingProperties.class)`。
                    var embedding = app.getBean(EmbeddingProperties.class);
                    // 开始校验实际结果 embedding.configured()).isTrue()，后续链式断言给出期望。
                    assertThat(embedding.configured()).isTrue();
                    // 开始校验实际结果 embedding.baseUrl()).isEqualTo("https://synthetic.invalid/compatible-mode/v1")，后续链式断言给出期望。
                    assertThat(embedding.baseUrl()).isEqualTo("https://synthetic.invalid/compatible-mode/v1");
                    // 开始校验实际结果 embedding.apiKey()).isEqualTo("synthetic-placeholder")，后续链式断言给出期望。
                    assertThat(embedding.apiKey()).isEqualTo("synthetic-placeholder");
                    // 开始校验实际结果 embedding.dimensions()).isEqualTo(1024)，后续链式断言给出期望。
                    assertThat(embedding.dimensions()).isEqualTo(1024);
                    // 开始校验实际结果 embedding.requestTimeout()).isEqualTo(Duration.ofSeconds(3))，后续链式断言给出期望。
                    assertThat(embedding.requestTimeout()).isEqualTo(Duration.ofSeconds(3));
                    // 开始校验实际结果 embedding.maxBatchSize()).isEqualTo(10)，后续链式断言给出期望。
                    assertThat(embedding.maxBatchSize()).isEqualTo(10);
                    // 开始校验实际结果 embedding.maxRetries()).isZero()，后续链式断言给出期望。
                    assertThat(embedding.maxRetries()).isZero();
                    // 计算chat（var）：`app.getBean(ChatProperties.class)`。
                    var chat = app.getBean(ChatProperties.class);
                    // 开始校验实际结果 chat.configured()).isTrue()，后续链式断言给出期望。
                    assertThat(chat.configured()).isTrue();
                    // 开始校验实际结果 chat.modelName()).isEqualTo("synthetic-chat-model")，后续链式断言给出期望。
                    assertThat(chat.modelName()).isEqualTo("synthetic-chat-model");
                    // 开始校验实际结果 chat.apiKey()).isEqualTo("synthetic-chat")，后续链式断言给出期望。
                    assertThat(chat.apiKey()).isEqualTo("synthetic-chat");
                    // 开始校验实际结果 chat.maxRetries()).isZero()，后续链式断言给出期望。
                    assertThat(chat.maxRetries()).isZero();
                    // 开始校验实际结果 chat.maxTokens()).isEqualTo(333)，后续链式断言给出期望。
                    assertThat(chat.maxTokens()).isEqualTo(333);
                    // 开始校验实际结果 chat.temperature()).isEqualTo(0.4)，后续链式断言给出期望。
                    assertThat(chat.temperature()).isEqualTo(0.4);
                    // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero()，后续链式断言给出期望。
                    assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero();
                    // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(7)，后续链式断言给出期望。
                    assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(7);
                });
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证商品及知识工作器都能够绑定非默认调度边界。
    void bothWorkerBeansBindNondefaultSchedulingBounds() {
        // 为本次上下文测试指定配置覆盖值。
        context.withPropertyValues(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.knowledge.index-worker.enabled=true", "smart-mall.knowledge.index-worker.jobs-per-poll=3",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.knowledge.index-worker.scan-interval-ms=2000", "smart-mall.knowledge.index-worker.initial-delay-ms=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000", "smart-mall.knowledge.index-worker.max-run-time=12s",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.search.product-worker.enabled=true", "smart-mall.search.product-worker.jobs-per-poll=2",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.search.product-worker.scan-interval-ms=3000", "smart-mall.search.product-worker.initial-delay-ms=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.search.product-worker.heartbeat-interval-ms=2000", "smart-mall.search.product-worker.max-run-time=15s",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.rag.recovery.enabled=false", "smart-mall.rag.recovery.batch-size=25",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.rag.recovery.scan-interval-ms=2000", "smart-mall.rag.recovery.initial-delay-ms=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.rag.recovery.grace-period=12s")
                // 运行当前配置的上下文测试，并在回调中检查启动或绑定结果。
                .run(app -> {
                    // 开始校验实际结果 app).hasNotFailed()，后续链式断言给出期望。
                    assertThat(app).hasNotFailed();
                    // 开始校验实际结果 app.getBean(KnowledgeIndexWorkerProperties.class))，后续链式断言给出期望。
                    assertThat(app.getBean(KnowledgeIndexWorkerProperties.class))
                            // 断言实际值等于期望值 new KnowledgeIndexWorkerProperties(true, 3, 2000, 0, 1000, Duration.ofSeconds(12。
                            .isEqualTo(new KnowledgeIndexWorkerProperties(true, 3, 2000, 0, 1000, Duration.ofSeconds(12)));
                    // 开始校验实际结果 app.getBean(ProductOutboxWorkerProperties.class))，后续链式断言给出期望。
                    assertThat(app.getBean(ProductOutboxWorkerProperties.class))
                            // 断言实际值等于期望值 new ProductOutboxWorkerProperties(true, 2, 3000, 0, 2000, Duration.ofSeconds(15。
                            .isEqualTo(new ProductOutboxWorkerProperties(true, 2, 3000, 0, 2000, Duration.ofSeconds(15)));
                    // 开始校验实际结果 app.getBean(RagStreamRecoveryProperties.class))，后续链式断言给出期望。
                    assertThat(app.getBean(RagStreamRecoveryProperties.class))
                            // 断言实际值等于期望值 new RagStreamRecoveryProperties(false, 25, 2000, 0, Duration.ofSeconds(12。
                            .isEqualTo(new RagStreamRecoveryProperties(false, 25, 2000, 0, Duration.ofSeconds(12)));
                });
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 application.yml 声明的环境变量能够传入实际客户端组件。
    void applicationYamlResolvesDocumentedEnvironmentNamesIntoClientBeans() {
        // 为本次上下文测试指定配置覆盖值。
        context.withInitializer(new ConfigDataApplicationContextInitializer()).withPropertyValues(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_EMBEDDING_BASE_URL=https://synthetic.invalid/compatible-mode/v1",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_EMBEDDING_API_KEY=synthetic-embedding", "MODEL_EMBEDDING_NAME=text-embedding-v4",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_EMBEDDING_DIMENSIONS=1024", "MODEL_EMBEDDING_MAX_RETRIES=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_CHAT_BASE_URL=https://synthetic.invalid/v1", "MODEL_CHAT_API_KEY=synthetic-chat",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_CHAT_NAME=synthetic-chat-model", "MODEL_CHAT_MAX_RETRIES=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "MODEL_DAILY_CHAT_CALLS=0", "MODEL_DAILY_EMBEDDING_CALLS=9",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "PRODUCT_OUTBOX_WORKER_ENABLED=false", "KNOWLEDGE_INDEX_WORKER_ENABLED=false",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "RAG_STREAM_RECOVERY_ENABLED=false", "RAG_STREAM_RECOVERY_BATCH_SIZE=17")
                // 运行当前配置的上下文测试，并在回调中检查启动或绑定结果。
                .run(app -> {
                    // 开始校验实际结果 app).hasNotFailed()，后续链式断言给出期望。
                    assertThat(app).hasNotFailed();
                    // 计算向量（var）：`app.getBean(EmbeddingProperties.class)`。
                    var embedding = app.getBean(EmbeddingProperties.class);
                    // 开始校验实际结果 embedding.configured()).isTrue()，后续链式断言给出期望。
                    assertThat(embedding.configured()).isTrue();
                    // 开始校验实际结果 embedding.apiKey()).isEqualTo("synthetic-embedding")，后续链式断言给出期望。
                    assertThat(embedding.apiKey()).isEqualTo("synthetic-embedding");
                    // 开始校验实际结果 embedding.dimensions()).isEqualTo(1024)，后续链式断言给出期望。
                    assertThat(embedding.dimensions()).isEqualTo(1024);
                    // 开始校验实际结果 embedding.maxRetries()).isZero()，后续链式断言给出期望。
                    assertThat(embedding.maxRetries()).isZero();
                    // 计算chat（var）：`app.getBean(ChatProperties.class)`。
                    var chat = app.getBean(ChatProperties.class);
                    // 开始校验实际结果 chat.configured()).isTrue()，后续链式断言给出期望。
                    assertThat(chat.configured()).isTrue();
                    // 开始校验实际结果 chat.modelName()).isEqualTo("synthetic-chat-model")，后续链式断言给出期望。
                    assertThat(chat.modelName()).isEqualTo("synthetic-chat-model");
                    // 开始校验实际结果 chat.maxRetries()).isZero()，后续链式断言给出期望。
                    assertThat(chat.maxRetries()).isZero();
                    // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero()，后续链式断言给出期望。
                    assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero();
                    // 开始校验实际结果 app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(9)，后续链式断言给出期望。
                    assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(9);
                    // 开始校验实际结果 app.getBean(RagStreamRecoveryProperties.class).enabled()).isFalse()，后续链式断言给出期望。
                    assertThat(app.getBean(RagStreamRecoveryProperties.class).enabled()).isFalse();
                    // 开始校验实际结果 app.getBean(RagStreamRecoveryProperties.class).batchSize()).isEqualTo(17)，后续链式断言给出期望。
                    assertThat(app.getBean(RagStreamRecoveryProperties.class).batchSize()).isEqualTo(17);
                });
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证非法配置导致启动失败，不被无参默认构造值掩盖。
    void invalidValuesFailStartupInsteadOfSilentlyUsingNoArgDefaults() {
        // 逐个处理 `new String[]{"smart-mall.chat.max-tokens=0", "smart-mall.embedding.max-batch-size=0", "smart-mall.embedding.d…` 中的 invalid。
        for (String invalid : new String[] {"smart-mall.chat.max-tokens=0", "smart-mall.embedding.max-batch-size=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.embedding.dimensions=0", "smart-mall.model.daily-budget.chat-calls=-1",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.knowledge.index-worker.jobs-per-poll=0",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.search.product-worker.heartbeat-interval-ms=25000",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "smart-mall.rag.recovery.grace-period=0s"}) {
            // 开始校验实际结果 app).hasFailed())，后续链式断言给出期望。
            context.withPropertyValues(invalid).run(app -> assertThat(app).hasFailed());
        }
    }

    // 标记 Spring 配置类，用于注册下方定义的组件。
    @Configuration(proxyBeanMethods = false)
    // 使用 EnableConfigurationProperties 元数据，按注解参数配置当前类型、方法或字段。
    @EnableConfigurationProperties({ChatProperties.class, EmbeddingProperties.class, ModelCallBudgetProperties.class,
            // 补充当前注解或调用需要的 Java 类型，具体处理范围由这些类型限定。
            KnowledgeIndexWorkerProperties.class, ProductOutboxWorkerProperties.class,
            // 补充当前注解或调用需要的 Java 类型，具体处理范围由这些类型限定。
            RagStreamRecoveryProperties.class})
    // 验证 ModelAndWorkerPropertyBinding 的实现、边界和失败处理；下方用例给出具体场景。
    static class Properties { }
}
