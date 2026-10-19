package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.bootstrap.model.ModelCallBudgetProperties;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.knowledge.application.KnowledgeIndexWorkerProperties;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
import com.example.smartmall.search.application.ProductOutboxWorkerProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;

/** Exercises Spring binding, rather than directly constructing records and bypassing the binder. */
class ModelAndWorkerPropertyBindingTests {
    final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(Properties.class);

    @Test
    void absentProvidersStayUnconfiguredAndWorkersStayDisabledWithSafeDefaults() {
        context.run(app -> {
            assertThat(app).hasNotFailed();
            assertThat(app.getBean(ChatProperties.class).configured()).isFalse();
            assertThat(app.getBean(ChatProperties.class).maxTokens()).isEqualTo(1024);
            assertThat(app.getBean(EmbeddingProperties.class).configured()).isFalse();
            assertThat(app.getBean(EmbeddingProperties.class).maxBatchSize()).isEqualTo(10);
            assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isEqualTo(200);
            assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(1000);
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).enabled()).isFalse();
            assertThat(app.getBean(ProductOutboxWorkerProperties.class).enabled()).isFalse();
            assertThat(app.getBean(RagStreamRecoveryProperties.class).enabled()).isTrue();
            assertThat(app.getBean(RagStreamRecoveryProperties.class).gracePeriod()).isEqualTo(Duration.ofSeconds(30));
        });
    }

    @Test
    void actualSpringBeansReceiveProviderSettingsAndExplicitZeroRetryAndBudget() {
        context.withPropertyValues(
                "smart-mall.embedding.base-url=https://synthetic.invalid/compatible-mode/v1",
                "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.model-name=text-embedding-v4",
                "smart-mall.embedding.dimensions=1024", "smart-mall.embedding.request-timeout=3s",
                "smart-mall.embedding.max-batch-size=32", "smart-mall.embedding.max-retries=0",
                "smart-mall.chat.base-url=https://synthetic.invalid/v1", "smart-mall.chat.api-key=synthetic-chat",
                "smart-mall.chat.model-name=synthetic-chat-model", "smart-mall.chat.max-retries=0",
                "smart-mall.chat.max-tokens=333", "smart-mall.chat.temperature=0.4",
                "smart-mall.model.daily-budget.chat-calls=0", "smart-mall.model.daily-budget.embedding-calls=7")
                .run(app -> {
                    assertThat(app).hasNotFailed();
                    var embedding = app.getBean(EmbeddingProperties.class);
                    assertThat(embedding.configured()).isTrue();
                    assertThat(embedding.baseUrl()).isEqualTo("https://synthetic.invalid/compatible-mode/v1");
                    assertThat(embedding.apiKey()).isEqualTo("synthetic-placeholder");
                    assertThat(embedding.dimensions()).isEqualTo(1024);
                    assertThat(embedding.requestTimeout()).isEqualTo(Duration.ofSeconds(3));
                    assertThat(embedding.maxBatchSize()).isEqualTo(10);
                    assertThat(embedding.maxRetries()).isZero();
                    var chat = app.getBean(ChatProperties.class);
                    assertThat(chat.configured()).isTrue();
                    assertThat(chat.modelName()).isEqualTo("synthetic-chat-model");
                    assertThat(chat.apiKey()).isEqualTo("synthetic-chat");
                    assertThat(chat.maxRetries()).isZero();
                    assertThat(chat.maxTokens()).isEqualTo(333);
                    assertThat(chat.temperature()).isEqualTo(0.4);
                    assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero();
                    assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(7);
                });
    }

    @Test
    void bothWorkerBeansBindNondefaultSchedulingBounds() {
        context.withPropertyValues(
                "smart-mall.knowledge.index-worker.enabled=true", "smart-mall.knowledge.index-worker.jobs-per-poll=3",
                "smart-mall.knowledge.index-worker.scan-interval-ms=2000", "smart-mall.knowledge.index-worker.initial-delay-ms=0",
                "smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000", "smart-mall.knowledge.index-worker.max-run-time=12s",
                "smart-mall.search.product-worker.enabled=true", "smart-mall.search.product-worker.jobs-per-poll=2",
                "smart-mall.search.product-worker.scan-interval-ms=3000", "smart-mall.search.product-worker.initial-delay-ms=0",
                "smart-mall.search.product-worker.heartbeat-interval-ms=2000", "smart-mall.search.product-worker.max-run-time=15s",
                "smart-mall.rag.recovery.enabled=false", "smart-mall.rag.recovery.batch-size=25",
                "smart-mall.rag.recovery.scan-interval-ms=2000", "smart-mall.rag.recovery.initial-delay-ms=0",
                "smart-mall.rag.recovery.grace-period=12s")
                .run(app -> {
                    assertThat(app).hasNotFailed();
                    assertThat(app.getBean(KnowledgeIndexWorkerProperties.class))
                            .isEqualTo(new KnowledgeIndexWorkerProperties(true, 3, 2000, 0, 1000, Duration.ofSeconds(12)));
                    assertThat(app.getBean(ProductOutboxWorkerProperties.class))
                            .isEqualTo(new ProductOutboxWorkerProperties(true, 2, 3000, 0, 2000, Duration.ofSeconds(15)));
                    assertThat(app.getBean(RagStreamRecoveryProperties.class))
                            .isEqualTo(new RagStreamRecoveryProperties(false, 25, 2000, 0, Duration.ofSeconds(12)));
                });
    }

    @Test
    void applicationYamlResolvesDocumentedEnvironmentNamesIntoClientBeans() {
        context.withInitializer(new ConfigDataApplicationContextInitializer()).withPropertyValues(
                "MODEL_EMBEDDING_BASE_URL=https://synthetic.invalid/compatible-mode/v1",
                "MODEL_EMBEDDING_API_KEY=synthetic-embedding", "MODEL_EMBEDDING_NAME=text-embedding-v4",
                "MODEL_EMBEDDING_DIMENSIONS=1024", "MODEL_EMBEDDING_MAX_RETRIES=0",
                "MODEL_CHAT_BASE_URL=https://synthetic.invalid/v1", "MODEL_CHAT_API_KEY=synthetic-chat",
                "MODEL_CHAT_NAME=synthetic-chat-model", "MODEL_CHAT_MAX_RETRIES=0",
                "MODEL_DAILY_CHAT_CALLS=0", "MODEL_DAILY_EMBEDDING_CALLS=9",
                "PRODUCT_OUTBOX_WORKER_ENABLED=false", "KNOWLEDGE_INDEX_WORKER_ENABLED=false",
                "RAG_STREAM_RECOVERY_ENABLED=false", "RAG_STREAM_RECOVERY_BATCH_SIZE=17")
                .run(app -> {
                    assertThat(app).hasNotFailed();
                    var embedding = app.getBean(EmbeddingProperties.class);
                    assertThat(embedding.configured()).isTrue();
                    assertThat(embedding.apiKey()).isEqualTo("synthetic-embedding");
                    assertThat(embedding.dimensions()).isEqualTo(1024);
                    assertThat(embedding.maxRetries()).isZero();
                    var chat = app.getBean(ChatProperties.class);
                    assertThat(chat.configured()).isTrue();
                    assertThat(chat.modelName()).isEqualTo("synthetic-chat-model");
                    assertThat(chat.maxRetries()).isZero();
                    assertThat(app.getBean(ModelCallBudgetProperties.class).chatCalls()).isZero();
                    assertThat(app.getBean(ModelCallBudgetProperties.class).embeddingCalls()).isEqualTo(9);
                    assertThat(app.getBean(RagStreamRecoveryProperties.class).enabled()).isFalse();
                    assertThat(app.getBean(RagStreamRecoveryProperties.class).batchSize()).isEqualTo(17);
                });
    }

    @Test
    void invalidValuesFailStartupInsteadOfSilentlyUsingNoArgDefaults() {
        for (String invalid : new String[] {"smart-mall.chat.max-tokens=0", "smart-mall.embedding.max-batch-size=0",
                "smart-mall.embedding.dimensions=0", "smart-mall.model.daily-budget.chat-calls=-1",
                "smart-mall.knowledge.index-worker.jobs-per-poll=0",
                "smart-mall.search.product-worker.heartbeat-interval-ms=25000",
                "smart-mall.rag.recovery.grace-period=0s"}) {
            context.withPropertyValues(invalid).run(app -> assertThat(app).hasFailed());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ChatProperties.class, EmbeddingProperties.class, ModelCallBudgetProperties.class,
            KnowledgeIndexWorkerProperties.class, ProductOutboxWorkerProperties.class,
            RagStreamRecoveryProperties.class})
    static class Properties { }
}
