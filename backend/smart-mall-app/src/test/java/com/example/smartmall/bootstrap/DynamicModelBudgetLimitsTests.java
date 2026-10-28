package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class DynamicModelBudgetLimitsTests {
    final StringRedisTemplate redis=mock(StringRedisTemplate.class);
    final ModelCallBudgetLimitsProvider limits=mock(ModelCallBudgetLimitsProvider.class);
    @Test void everyAttemptReadsCurrentLimitsWithoutReplacingCounterKeys() {
        when(limits.current()).thenReturn(new ModelCallBudgetLimits(2,7),new ModelCallBudgetLimits(0,9));
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")),eq("2"))).thenReturn(0L);
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")),eq("0"))).thenReturn(50L);
        var budget=new RedisModelCallBudget(redis,limits);budget.consume(ModelCallBudget.Kind.CHAT);
        assertThatThrownBy(()->budget.consume(ModelCallBudget.Kind.CHAT)).isInstanceOf(RateLimitException.class);
        verify(limits,times(2)).current();
    }
    @Test void settingsOutageDoesNotReachRedisOrBypassTheGate() {
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        assertThatThrownBy(()->new RedisModelCallBudget(redis,limits).consume(ModelCallBudget.Kind.CHAT)).isInstanceOf(ApiException.class);verifyNoInteractions(redis);
    }
    @Test void snapshotUsesCurrentLimitsAndPreservesObservedUsedValues() {
        when(limits.current()).thenReturn(new ModelCallBudgetLimits(1,9));
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")))).thenReturn("172800:2:5");
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),eq(List.of("smart-mall:model:{daily-budget}:EMBEDDING")))).thenReturn("172800:2:7");
        var result=new RedisModelCallBudget(redis,limits).snapshot();assertThat(result.chatLimit()).isEqualTo(1);assertThat(result.chatUsed()).isEqualTo(5);assertThat(result.embeddingUsed()).isEqualTo(7);
    }
}
