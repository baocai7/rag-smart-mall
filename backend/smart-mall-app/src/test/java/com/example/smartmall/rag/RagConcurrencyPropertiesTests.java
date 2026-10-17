package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.RagConcurrencyProperties;
import org.junit.jupiter.api.Test;

class RagConcurrencyPropertiesTests {

    @Test
    void usesConservativeOwnerAndModelDefaults() {
        assertThat(new RagConcurrencyProperties(0, 0, 0))
                .isEqualTo(new RagConcurrencyProperties(1, 1, 2));
    }

    @Test
    void rejectsUnboundedOrNonPositiveLimits() {
        assertThatThrownBy(() -> new RagConcurrencyProperties(65, 1, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RagConcurrencyProperties(1, 1, 129))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RagConcurrencyProperties(-1, 1, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
