package com.example.smartmall.rag.domain;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Provider-neutral boundary for bounded chat completion and streaming generation. */
public interface ChatClient {

    ChatCompletion complete(ChatRequest request);

    void stream(ChatRequest request, Consumer<ChatDelta> sink);

    record ChatRequest(List<Message> messages, int maxTokens, double temperature) {
        public ChatRequest {
            if (messages == null || messages.isEmpty() || messages.size() > 32) {
                throw new IllegalArgumentException("messages must contain 1 to 32 values.");
            }
            messages = List.copyOf(messages);
            if (messages.stream().anyMatch(Objects::isNull)) {
                throw new IllegalArgumentException("messages must not contain null values.");
            }
            if (maxTokens < 1 || maxTokens > 8_192) {
                throw new IllegalArgumentException("maxTokens must be between 1 and 8192.");
            }
            if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
                throw new IllegalArgumentException("temperature must be between 0 and 2.");
            }
        }
    }

    record Message(String role, String content) {
        public Message {
            if (role == null || !List.of("system", "user", "assistant").contains(role)
                    || content == null || content.isBlank() || content.length() > 20_000) {
                throw new IllegalArgumentException("Chat message role/content is invalid.");
            }
            role = role.trim();
            content = content.strip();
        }
    }

    record ChatCompletion(String text, String finishReason, Usage usage) {
        public ChatCompletion {
            if (text == null || text.length() > 50_000) {
                throw new IllegalArgumentException("Chat completion text is invalid.");
            }
            finishReason = finishReason == null ? "" : finishReason;
            usage = usage == null ? Usage.empty() : usage;
        }
    }

    record ChatDelta(String text, boolean done, String finishReason, Usage usage) {
        public ChatDelta {
            if (text == null || text.length() > 10_000) {
                throw new IllegalArgumentException("Chat delta text is invalid.");
            }
            finishReason = finishReason == null ? "" : finishReason;
            usage = usage == null ? Usage.empty() : usage;
        }
    }

    record Usage(int promptTokens, int completionTokens, int totalTokens) {
        public Usage {
            if (promptTokens < 0 || completionTokens < 0 || totalTokens < 0
                    || promptTokens > 10_000_000 || completionTokens > 10_000_000
                    || totalTokens > 10_000_000) {
                throw new IllegalArgumentException("Chat usage is invalid.");
            }
        }

        public static Usage empty() {
            return new Usage(0, 0, 0);
        }
    }
}
