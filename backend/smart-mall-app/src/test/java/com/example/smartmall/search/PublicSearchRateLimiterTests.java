package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.ClientAddressFingerprintService;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
import com.example.smartmall.search.infrastructure.RedisPublicSearchRateLimiter;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class PublicSearchRateLimiterTests {
    @Test
    void redisFailureHasNoUpstreamCauseAndNeverFailsOpen() {
        var redis = mock(StringRedisTemplate.class);
        var fingerprints = mock(ClientAddressFingerprintService.class);
        when(fingerprints.forPublicSearch(anyString())).thenReturn("a".repeat(64));
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("SECRET Redis credentials"));
        var limiter = new RedisPublicSearchRateLimiter(redis, new PublicProductSearchProperties(false), fingerprints);
        assertThatThrownBy(() -> limiter.checkAllowed("203.0.113.4"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause()
                .hasMessage("Product search is temporarily unavailable.");
    }

    @Test
    void invalidLimitAndWindowCannotDisableProtection() {
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 0, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 10001, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 60, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 60, Duration.ofHours(2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingAddressOrScriptResultIsUnavailable() {
        var redis = mock(StringRedisTemplate.class);
        var fingerprints = mock(ClientAddressFingerprintService.class);
        when(fingerprints.forPublicSearch(anyString())).thenReturn("a".repeat(64));
        var limiter = new RedisPublicSearchRateLimiter(redis, new PublicProductSearchProperties(false), fingerprints);
        assertThatThrownBy(() -> limiter.checkAllowed(null)).isInstanceOf(ProductSearchUnavailableException.class);
        assertThatThrownBy(() -> limiter.checkAllowed("203.0.113.4"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause();
    }
}
