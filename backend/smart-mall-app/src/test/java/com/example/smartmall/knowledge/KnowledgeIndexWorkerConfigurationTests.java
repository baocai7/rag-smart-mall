package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.infrastructure.KnowledgeIndexWorkerConfiguration;
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class KnowledgeIndexWorkerConfigurationTests {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(Properties.class, KnowledgeIndexWorkerConfiguration.class,
                    KnowledgeIndexJobExecutor.class, KnowledgeIndexJobScheduler.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(KnowledgeIndexJobWorkerService.class, () -> mock(KnowledgeIndexJobWorkerService.class))
            .withBean(KnowledgeParseWorkerService.class, () -> mock(KnowledgeParseWorkerService.class))
            .withBean(KnowledgeEmbeddingWorkerService.class, () -> mock(KnowledgeEmbeddingWorkerService.class))
            .withBean(KnowledgeIndexJobStageService.class, () -> mock(KnowledgeIndexJobStageService.class))
            .withBean(KnowledgeIndexJobCompletionService.class, () -> mock(KnowledgeIndexJobCompletionService.class))
            .withBean(KnowledgeIndexReadAliasPort.class, () -> mock(KnowledgeIndexReadAliasPort.class));

    @Test
    void disabledByDefaultAndDoesNotCreateBackgroundExecutors() {
        context.run(app -> {
            assertThat(app).hasNotFailed().doesNotHaveBean(KnowledgeIndexJobScheduler.class)
                    .doesNotHaveBean(KnowledgeIndexJobExecutor.class).doesNotHaveBean("knowledgeIndexHeartbeatScheduler");
        });
    }

    @Test
    void optInBindsDefaultsAndWiresDedicatedWorkerAndHeartbeatThreads() {
        context.withPropertyValues("smart-mall.knowledge.index-worker.enabled=true").run(app -> {
            assertThat(app).hasNotFailed().hasSingleBean(KnowledgeIndexJobScheduler.class)
                    .hasSingleBean(KnowledgeIndexJobExecutor.class).hasBean("knowledgeIndexHeartbeatScheduler")
                    .hasBean("knowledgeIndexTaskScheduler").hasBean("taskScheduler");
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).heartbeatIntervalMs()).isEqualTo(20000);
            assertThat(app.getBean(KnowledgeIndexWorkerProperties.class).jobsPerPoll()).isEqualTo(1);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(KnowledgeIndexWorkerProperties.class)
    static class Properties { }
}
