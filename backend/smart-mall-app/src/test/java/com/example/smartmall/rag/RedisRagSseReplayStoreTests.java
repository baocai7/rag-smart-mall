package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.example.smartmall.rag.domain.RagSseEventType;
import com.example.smartmall.rag.infrastructure.RedisRagSseReplayStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisRagSseReplayStoreTests {

    private static final String TRACE = "01K80000000000000000000031";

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

    private RagSseEvent event(String id, long sequence) {
        return new RagSseEvent(id, RagSseEventType.TOKEN, sequence, TRACE,
                java.util.Map.of("sequence", sequence, "text", "token"));
    }

    private String write(ObjectMapper mapper, RagSseEvent event) {
        try {
            return mapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
