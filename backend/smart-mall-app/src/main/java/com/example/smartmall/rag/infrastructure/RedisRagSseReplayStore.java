package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.RagSseProperties;
import com.example.smartmall.rag.application.RagSseReplayStore;
import com.example.smartmall.rag.application.RagSseReplayWindowExpiredException;
import com.example.smartmall.rag.domain.RagSseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.DeserializationFeature;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/** Redis list backed replay window with a hard event and TTL bound. */
@Repository
public class RedisRagSseReplayStore implements RagSseReplayStore {

    private static final String KEY_PREFIX = "smart-mall:rag:sse:v1:";
    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    private static final DefaultRedisScript<Long> APPEND = new DefaultRedisScript<>("""
            redis.call('LREM', KEYS[1], 1, ARGV[1])
            redis.call('RPUSH', KEYS[1], ARGV[1])
            redis.call('LTRIM', KEYS[1], -tonumber(ARGV[2]), -1)
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return redis.call('LLEN', KEYS[1])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final ObjectReader eventReader;
    private final RagSseProperties properties;

    public RedisRagSseReplayStore(StringRedisTemplate redis, ObjectMapper mapper,
            RagSseProperties properties) {
        this.redis = redis;
        this.mapper = mapper;
        this.eventReader = mapper.readerFor(RagSseEvent.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.properties = properties;
    }

    @Override
    public void append(RagSseEvent event) {
        validateTraceId(event == null ? null : event.traceId());
        try {
            String key = key(event.traceId());
            String encoded = mapper.writeValueAsString(event);
            Long retained = redis.execute(APPEND, List.of(key), encoded,
                    Integer.toString(properties.replayMaxEvents()),
                    Long.toString(properties.replayTtl().toMillis()));
            if (retained == null || retained < 1 || retained > properties.replayMaxEvents()) {
                throw new IllegalStateException("RAG SSE replay append returned an invalid result.");
            }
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
                if (hasLastEventId(lastEventId)) throw new RagSseReplayWindowExpiredException();
                return List.of();
            }
            List<RagSseEvent> events = new ArrayList<>();
            boolean found = lastEventId == null || lastEventId.isBlank();
            for (String value : encoded) {
                RagSseEvent event = eventReader.readValue(value);
                if (!traceId.equals(event.traceId())) {
                    throw new IllegalStateException("RAG SSE replay event trace does not match.");
                }
                if (found) {
                    events.add(event);
                } else if (event.eventId().equals(lastEventId)) {
                    found = true;
                }
            }
            if (!found) throw new RagSseReplayWindowExpiredException();
            return List.copyOf(events);
        } catch (RagSseReplayWindowExpiredException exception) {
            throw exception;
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

    private boolean hasLastEventId(String lastEventId) {
        return lastEventId != null && !lastEventId.isBlank();
    }
}
