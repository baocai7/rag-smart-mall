package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.bootstrap.model.ModelCallBudgetProperties;
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisModelCallBudgetTests {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @Test
    void snapshotMapsBothCountersToOneUtcResetBoundary() {
        when(redis.execute(any(RedisScript.class), anyList()))
                .thenReturn("1729468800:20017:7", "1729468800:20017:11");

        var snapshot = new RedisModelCallBudget(redis, new ModelCallBudgetProperties(20, 30)).snapshot();

        assertThat(snapshot.chatLimit()).isEqualTo(20);
        assertThat(snapshot.chatUsed()).isEqualTo(7);
        assertThat(snapshot.embeddingLimit()).isEqualTo(30);
        assertThat(snapshot.embeddingUsed()).isEqualTo(11);
        assertThat(snapshot.resetsAt().getEpochSecond()).isEqualTo((20017L + 1) * 86400);
    }

    @Test
    void malformedOrInconsistentRedisStateFailsClosed() {
        when(redis.execute(any(RedisScript.class), anyList()))
                .thenReturn("1729468800:20017:7", "1729468800:20018:11");

        assertThatThrownBy(() -> new RedisModelCallBudget(redis, new ModelCallBudgetProperties()).snapshot())
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test
    void missingCounterFailsClosedWithoutLeakingRedisDetails() {
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(null);

        assertThatThrownBy(() -> new RedisModelCallBudget(redis, new ModelCallBudgetProperties()).snapshot())
                .isInstanceOf(ApiException.class)
                .hasMessage("Model call budget control is temporarily unavailable.");
    }
}
