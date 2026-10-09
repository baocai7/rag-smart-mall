package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class KnowledgeIndexRetryPolicyTests {

    @Test
    void retriesOnlyFailedJobsWithinConfiguredBudget() {
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 0, 3)).isTrue();
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 2, 3)).isTrue();
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", 3, 3)).isFalse();
        assertThat(KnowledgeIndexRetryPolicy.canRetry("SUCCEEDED", 0, 3)).isFalse();
        assertThat(KnowledgeIndexRetryPolicy.canRetry("FAILED", -1, 3)).isFalse();
    }

    @Test
    void exponentialDelayIsBounded() {
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(0)).isEqualTo(Duration.ofSeconds(30));
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(2)).isEqualTo(Duration.ofSeconds(120));
        assertThat(KnowledgeIndexRetryPolicy.delayBeforeRetry(10)).isEqualTo(Duration.ofMinutes(15));
        assertThatThrownBy(() -> KnowledgeIndexRetryPolicy.delayBeforeRetry(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
