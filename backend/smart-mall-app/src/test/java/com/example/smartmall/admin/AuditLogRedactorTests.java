package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.admin.infrastructure.AuditLogRedactor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class AuditLogRedactorTests {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AuditLogRedactor redactor = new AuditLogRedactor(mapper);

    @Test
    void recursivelyRedactsSensitiveKeysInObjectsAndArrays() throws Exception {
        String result = redactor.redact("""
                {"status":"ACTIVE","nested":[{"access_token":"secret-token",
                "emailAddress":"person@example.test","identity_card":"id-value",
                "receiverName":"Jane Doe","safeCount":3}]}
                """);

        JsonNode json = mapper.readTree(result);
        assertThat(json.path("status").asText()).isEqualTo("ACTIVE");
        JsonNode nested = json.path("nested").get(0);
        assertThat(nested.path("access_token").asText()).isEqualTo("[REDACTED]");
        assertThat(nested.path("emailAddress").asText()).isEqualTo("[REDACTED]");
        assertThat(nested.path("identity_card").asText()).isEqualTo("[REDACTED]");
        assertThat(nested.path("receiverName").asText()).isEqualTo("[REDACTED]");
        assertThat(nested.path("safeCount").asInt()).isEqualTo(3);
    }

    @Test
    void malformedAuditJsonFailsClosed() {
        assertThat(redactor.redact("{not-json")).isEqualTo("{\"redacted\":true}");
        assertThat(redactor.redact(null)).isNull();
    }
}
