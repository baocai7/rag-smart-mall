package com.example.smartmall.knowledge.application;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
public class KnowledgeIndexJobScheduler {
    private final KnowledgeIndexJobWorkerService leases;
    private final KnowledgeIndexJobExecutor executor;
    private final KnowledgeIndexWorkerProperties properties;

    public KnowledgeIndexJobScheduler(KnowledgeIndexJobWorkerService leases,
            KnowledgeIndexJobExecutor executor, KnowledgeIndexWorkerProperties properties) {
        this.leases = leases;
        this.executor = executor;
        this.properties = properties;
    }

    @Scheduled(scheduler = "knowledgeIndexTaskScheduler",
            initialDelayString = "${smart-mall.knowledge.index-worker.initial-delay-ms:10000}",
            fixedDelayString = "${smart-mall.knowledge.index-worker.scan-interval-ms:5000}")
    public void poll() {
        for (int i = 0; i < properties.jobsPerPoll(); i++) {
            if (Thread.currentThread().isInterrupted()) return;
            // Every acquisition has a different owner token, including reclaims by the same JVM.
            String workerId = "knowledge-" + UUID.randomUUID();
            var claims = leases.claim(workerId, 1);
            if (claims.isEmpty()) return;
            executor.execute(claims.getFirst(), workerId);
        }
    }
}
