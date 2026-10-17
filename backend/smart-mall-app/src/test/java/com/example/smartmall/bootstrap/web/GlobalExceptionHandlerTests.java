package com.example.smartmall.bootstrap.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class GlobalExceptionHandlerTests {

    @Test
    void rateLimitResponseIncludesRetryAfterAndIsNotCacheable() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleRateLimit(new RateLimitException(17));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("17");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.RATE_LIMITED.code());
    }
}
