package com.example.smartmall.admin.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Locale;
import java.util.Set;

/** Redacts sensitive audit values before audit rows leave the persistence adapter. */
public final class AuditLogRedactor {
    private static final Set<String> SENSITIVE_KEY_PARTS = Set.of(
            "password", "token", "secret", "apikey", "authorization", "mobile", "phone",
            "address", "cipher", "privatekey", "cookie", "credential", "email",
            "identity", "idcard", "bankcard", "receiver");

    private final ObjectMapper mapper;

    public AuditLogRedactor(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String redact(String value) {
        if (value == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(redactNode(mapper.readTree(value)));
        } catch (Exception exception) {
            return "{\"redacted\":true}";
        }
    }

    private JsonNode redactNode(JsonNode node) {
        if (node.isObject()) {
            ObjectNode copy = mapper.createObjectNode();
            node.fields().forEachRemaining(entry -> {
                String normalizedKey = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[-_]", "");
                if (SENSITIVE_KEY_PARTS.stream().anyMatch(normalizedKey::contains)) {
                    copy.put(entry.getKey(), "[REDACTED]");
                } else {
                    copy.set(entry.getKey(), redactNode(entry.getValue()));
                }
            });
            return copy;
        }
        if (node.isArray()) {
            var array = mapper.createArrayNode();
            node.forEach(value -> array.add(redactNode(value)));
            return array;
        }
        return node.deepCopy();
    }
}
