package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.application.RagSseReplayStore;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/** Redis list backed replay window with a hard event and TTL bound. */
@Repository
public class RedisRagSseReplayStore implements RagSseReplayStore {

    private static final String KEY_PREFIX = "smart-mall:rag:sse:v1:";
    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final RagSseProperties properties;

    public RedisRagSseReplayStore(StringRedisTemplate redis, ObjectMapper mapper,
            RagSseProperties properties) {
        this.redis = redis;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Override
    public void append(RagSseEvent event) {
        validateTraceId(event == null ? null : event.traceId());
        try {
            String key = key(event.traceId());
            String encoded = mapper.writeValueAsString(event);
            ListOperations<String, String> lists = redis.opsForList();
            lists.remove(key, 1, encoded);
            lists.rightPush(key, encoded);
            lists.trim(key, -properties.replayMaxEvents(), -1);
            redis.expire(key, properties.replayTtl());
        } catch (Exception exception) {
            throw new IllegalStateException("RAG SSE replay store is unavailable.", exception);
        }
    }

    @Override
    public List<RagSseEvent> replayAfter(String traceId, String lastEventId) {
        validateTraceId(traceId);
        try {
            List<String> encoded = redis.opsForList().range(key(traceId), 0, properties.replayMaxEvents() - 1);
            if (encoded == null || encoded.isEmpty()) {
                return List.of();
            }
            List<RagSseEvent> events = new ArrayList<>();
            boolean found = lastEventId == null || lastEventId.isBlank();
            for (String value : encoded) {
                RagSseEvent event = mapper.readValue(value, RagSseEvent.class);
                if (!traceId.equals(event.traceId())) {
                    throw new IllegalStateException("RAG SSE replay event trace does not match.");
                }
                if (found) {
                    events.add(event);
                } else if (event.eventId().equals(lastEventId)) {
                    found = true;
                }
            }
            return List.copyOf(events);
        } catch (Exception exception) {
            throw new IllegalStateException("RAG SSE replay store is unavailable.", exception);
        }
    }

    private String key(String traceId) {
        return KEY_PREFIX + traceId;
    }

    private void validateTraceId(String traceId) {
        if (traceId == null || !ULID.matcher(traceId).matches()) {
            throw new IllegalArgumentException("traceId must be a valid ULID.");
        }
    }
}
