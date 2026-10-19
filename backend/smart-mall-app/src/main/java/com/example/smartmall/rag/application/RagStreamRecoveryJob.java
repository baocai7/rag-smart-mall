package com.example.smartmall.rag.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.rag.recovery", name = "enabled", havingValue = "true",
        matchIfMissing = true)
public class RagStreamRecoveryJob {

    private final RagStreamRecoveryService recovery;

    public RagStreamRecoveryJob(RagStreamRecoveryService recovery) {
        this.recovery = recovery;
    }

    @Scheduled(initialDelayString = "${smart-mall.rag.recovery.initial-delay-ms:30000}",
            fixedDelayString = "${smart-mall.rag.recovery.scan-interval-ms:30000}")
    public void recover() {
        recovery.recoverBatch();
    }
}
