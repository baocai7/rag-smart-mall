package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.application.RagSseReplayWindowExpiredException;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.infrastructure.RedisRagSseReplayStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisRagSseReplayStoreTests {

    private static final String TRACE = "01K80000000000000000000031";

    @Test
    void appendsTrimsAndAppliesTtlInOneRedisScript() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
                .thenReturn(1L);
        ObjectMapper mapper = new ObjectMapper();
        RagSseEvent event = event("01K80000000000000000000032", 0);
        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, mapper,
                new RagSseProperties(java.time.Duration.ofSeconds(30), 2, null));

        store.append(event);

        verify(redis).execute(any(RedisScript.class),
                org.mockito.ArgumentMatchers.eq(List.of("smart-mall:rag:sse:v1:" + TRACE)),
                org.mockito.ArgumentMatchers.eq(write(mapper, event)),
                org.mockito.ArgumentMatchers.eq("2"), org.mockito.ArgumentMatchers.eq("30000"));
        org.mockito.Mockito.verifyNoMoreInteractions(redis);
    }

    @Test
    void replaysOnlyEventsAfterLastIdAndUsesBoundedListOperations() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ListOperations<String, String> lists = mock(ListOperations.class);
        when(redis.opsForList()).thenReturn(lists);
        RagSseEvent first = event("01K80000000000000000000032", 0);
        RagSseEvent second = event("01K80000000000000000000033", 1);
        ObjectMapper mapper = new ObjectMapper();
        when(lists.range(any(), any(Long.class), any(Long.class))).thenReturn(List.of(
                write(mapper, first), write(mapper, second)));

        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, mapper,
                new RagSseProperties(null, 200, null));

        assertThat(store.replayAfter(TRACE, first.eventId())).extracting(RagSseEvent::eventId)
                .containsExactly(second.eventId());
    }

    @Test
    void missingLastEventFailsAsExpiredInsteadOfReturningAmbiguousEmptySuccess() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ListOperations<String, String> lists = mock(ListOperations.class);
        when(redis.opsForList()).thenReturn(lists);
        when(lists.range(any(), any(Long.class), any(Long.class))).thenReturn(List.of());
        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, new ObjectMapper(),
                new RagSseProperties(null, 200, null));

        assertThatThrownBy(() -> store.replayAfter(TRACE, "01K80000000000000000000099"))
                .isInstanceOf(RagSseReplayWindowExpiredException.class);
        assertThat(store.replayAfter(TRACE, null)).isEmpty();
    }

    private RagSseEvent event(String id, long sequence) {
        return new RagSseEvent(id, RagSseEventType.TOKEN, sequence, TRACE,
                java.util.Map.of("sequence", sequence, "text", "token"));
    }

    @Test
    void replayPreservesDecimalMoneyAndItsScaleInsteadOfConvertingToDouble() {
        StringRedisTemplate redis=mock(StringRedisTemplate.class);ListOperations<String,String> lists=mock(ListOperations.class);
        when(redis.opsForList()).thenReturn(lists);ObjectMapper mapper=new ObjectMapper();
        var original=new RagSseEvent("01K80000000000000000000032",RagSseEventType.DONE,5,TRACE,
                java.util.Map.of("price",new java.math.BigDecimal("9999999999.99"),"matchingPrice",new java.math.BigDecimal("100.00")));
        when(lists.range(any(),any(Long.class),any(Long.class))).thenReturn(List.of(write(mapper,original)));
        var store=new RedisRagSseReplayStore(redis,mapper,new RagSseProperties(null,200,null));
        var replay=store.replayAfter(TRACE,null).getFirst();assertThat(replay.data().get("matchingPrice")).isEqualTo(new java.math.BigDecimal("100.00"));
        assertThat(write(mapper,replay)).isEqualTo(write(mapper,original));
    }

    private String write(ObjectMapper mapper, RagSseEvent event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
