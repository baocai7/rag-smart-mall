package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.knowledge.infrastructure.KnowledgeIndexWorkerConfiguration;
import com.example.smartmall.search.infrastructure.ProductOutboxWorkerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class WorkerSchedulingConfigurationTests {
    @Test
    void productAndKnowledgeWorkersCanBeEnabledTogether() {
        new ApplicationContextRunner().withUserConfiguration(
                ProductOutboxWorkerConfiguration.class, KnowledgeIndexWorkerConfiguration.class)
                .withPropertyValues("smart-mall.search.product-worker.enabled=true",
                        "smart-mall.knowledge.index-worker.enabled=true")
                .run(app -> assertThat(app).hasNotFailed().hasBean("taskScheduler")
                        .hasBean("knowledgeIndexTaskScheduler").hasBean("productOutboxTaskScheduler"));
    }
}
