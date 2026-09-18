package com.example.smartmall.shared.trace;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TraceIdGeneratorTests {

    private final TraceIdGenerator generator = new TraceIdGenerator();

    @Test
    void generatesCrockfordBase32Ulid() {
        String first = generator.next();
        String second = generator.next();

        assertThat(first).matches("[0-9A-HJKMNP-TV-Z]{26}");
        assertThat(second).matches("[0-9A-HJKMNP-TV-Z]{26}");
        assertThat(second).isNotEqualTo(first);
    }
}
