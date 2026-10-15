package com.example.smartmall.rag.domain;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** In-memory contract state for one stream; transport and replay storage are separate concerns. */
public final class RagSseStream {

    private static final Pattern ULID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    private static final Pattern EVENT_ID = Pattern.compile("[0-9A-HJKMNP-TV-Z]{26}");
    private static final Set<String> SECRET_KEYS = Set.of(
            "access_token", "refresh_token", "authorization", "apikey", "api_key", "secret",
            "private_key", "prompt", "password", "credential", "credentials");
    private static final Set<String> STATUS_STAGES = Set.of("RETRIEVING", "TOOL_CALLING", "GENERATING", "DEGRADED");
    private final List<RagSseEvent> events = new ArrayList<>();
    private final Set<String> eventIds = new HashSet<>();
    private final Set<String> pendingToolCalls = new HashSet<>();
    private boolean terminal;
    private boolean retrievalStatusSeen;
    private boolean retrievalSeen;
    private boolean toolCalling;
    private boolean generating;
    private boolean citationsStarted;

    public void append(RagSseEvent event) {
        validateEvent(event);
        if (terminal) {
            throw conflict("A terminal SSE event has already been emitted.");
        }
        if (events.isEmpty()) {
            if (event.type() != RagSseEventType.ACCEPTED || event.sequence() != 0) {
                throw conflict("The first SSE event must be accepted with sequence 0.");
            }
        } else {
            RagSseEvent previous = events.get(events.size() - 1);
            if (event.sequence() <= previous.sequence()) {
                throw conflict("SSE sequence must increase strictly.");
            }
            if (event.type() == RagSseEventType.ACCEPTED) {
                throw conflict("accepted may only be emitted once as the first event.");
            }
        }
        validateTransition(event);
        eventIds.add(event.eventId());
        events.add(event);
        terminal = event.type().terminal();
    }

    public List<RagSseEvent> snapshot() {
        return List.copyOf(events);
    }

    public boolean terminal() {
        return terminal;
    }

    private void validateEvent(RagSseEvent event) {
        if (event == null || !EVENT_ID.matcher(event.eventId()).matches()) {
            throw validation("eventId must be a valid ULID.");
        }
        if (event.traceId().isBlank() || !ULID.matcher(event.traceId()).matches()) {
            throw validation("traceId must be a valid ULID.");
        }
        if (event.sequence() < 0) {
            throw validation("sequence must not be negative.");
        }
        if (event.data() == null) {
            throw validation("SSE data must not be null.");
        }
        if (eventIds.contains(event.eventId())) {
            throw conflict("SSE eventId must be unique within a stream.");
        }
        rejectSecrets(event.data());
        switch (event.type()) {
            case ACCEPTED -> require(event, "sessionId", "messageId");
            case STATUS -> {
                require(event, "stage");
                if (!(event.data().get("stage") instanceof String stage)
                        || !STATUS_STAGES.contains(stage.toUpperCase(Locale.ROOT))) {
                    throw validation("status.stage is invalid.");
                }
            }
            case RETRIEVAL -> require(event, "count", "durationMs");
            case TOKEN -> require(event, "sequence", "text");
            case CITATION -> require(event, "index", "sourceId", "sourceTitle", "pageFrom", "pageTo", "productId",
                    "quote");
            case TOOL_CALL -> require(event, "callId", "toolCode");
            case TOOL_RESULT -> require(event, "callId", "status", "source", "timestamp", "data");
            case DONE -> {
                require(event, "status", "messageId", "durationMs");
                if (!Set.of("COMPLETED", "DEGRADED").contains(String.valueOf(event.data().get("status")))) {
                    throw validation("done.status is invalid.");
                }
            }
            case ERROR -> require(event, "code", "message", "retryable");
        }
    }

    private void validateTransition(RagSseEvent event) {
        switch (event.type()) {
            case ACCEPTED -> { }
            case STATUS -> {
                String stage = String.valueOf(event.data().get("stage")).toUpperCase(Locale.ROOT);
                if ("RETRIEVING".equals(stage)) {
                    if (retrievalStatusSeen || retrievalSeen || generating) {
                        throw conflict("RETRIEVING status is out of order.");
                    }
                    retrievalStatusSeen = true;
                } else if ("TOOL_CALLING".equals(stage)) {
                    if (!retrievalSeen || generating) {
                        throw conflict("TOOL_CALLING status is out of order.");
                    }
                    toolCalling = true;
                } else if ("GENERATING".equals(stage)) {
                    if (!retrievalSeen || generating || !pendingToolCalls.isEmpty()) {
                        throw conflict("GENERATING status is out of order.");
                    }
                    generating = true;
                    toolCalling = false;
                } else if (!retrievalSeen || generating) {
                    throw conflict("DEGRADED status is out of order.");
                }
            }
            case RETRIEVAL -> {
                if (!retrievalStatusSeen || retrievalSeen || generating) {
                    throw conflict("retrieval event is out of order.");
                }
                retrievalSeen = true;
            }
            case TOOL_CALL -> {
                String callId = String.valueOf(event.data().get("callId"));
                if (!retrievalSeen || !toolCalling || generating || !pendingToolCalls.add(callId)) {
                    throw conflict("tool_call event is out of order or duplicated.");
                }
            }
            case TOOL_RESULT -> {
                String callId = String.valueOf(event.data().get("callId"));
                if (!retrievalSeen || !toolCalling || generating || !pendingToolCalls.remove(callId)) {
                    throw conflict("tool_result has no matching pending tool_call.");
                }
            }
            case TOKEN -> {
                if (!generating || citationsStarted) {
                    throw conflict("token event is out of order.");
                }
            }
            case CITATION -> {
                if (!generating) {
                    throw conflict("citation event must follow GENERATING status.");
                }
                citationsStarted = true;
            }
            case DONE -> {
                if (!retrievalSeen || !generating) {
                    throw conflict("done event requires retrieval and GENERATING status.");
                }
            }
            case ERROR -> { }
        }
    }

    private void require(RagSseEvent event, String... keys) {
        for (String key : keys) {
            if (!event.data().containsKey(key) || event.data().get(key) == null) {
                throw validation("SSE data field is required: " + key);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void rejectSecrets(Object value) {
        if (value instanceof java.util.Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (entry.getKey() instanceof String key && SECRET_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
                    throw validation("SSE data contains a forbidden sensitive field.");
                }
                rejectSecrets(entry.getValue());
            }
        } else if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                rejectSecrets(item);
            }
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
