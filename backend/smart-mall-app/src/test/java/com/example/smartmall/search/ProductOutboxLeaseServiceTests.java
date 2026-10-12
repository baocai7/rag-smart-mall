package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.ProductOutboxLeaseService;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.domain.ProductOutboxRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProductOutboxLeaseServiceTests {
    private final ProductOutboxRepository repository = mock(ProductOutboxRepository.class);
    private final ProductOutboxLeaseService service = new ProductOutboxLeaseService(repository);

    @Test
    void claimNormalizesWorkerAndUsesBoundedLeaseAndRetries() {
        when(repository.claimBatch(eq("worker"), eq(10), eq(3), any(), any())).thenReturn(List.of());
        assertEquals(List.of(), service.claim(" worker ", 10));
        var now = ArgumentCaptor.forClass(LocalDateTime.class);
        var leaseUntil = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).claimBatch(eq("worker"), eq(10), eq(3), now.capture(), leaseUntil.capture());
        assertEquals(Duration.ofSeconds(60), Duration.between(now.getValue(), leaseUntil.getValue()));
    }

    @Test
    void rejectsInvalidClaimsAndBatchesBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class, () -> service.claim(" ", 1));
        assertThrows(IllegalArgumentException.class, () -> service.claim("x".repeat(129), 1));
        assertThrows(IllegalArgumentException.class, () -> service.claim("worker", 0));
        assertThrows(IllegalArgumentException.class, () -> service.claim("worker", 101));
        assertThrows(IllegalArgumentException.class, () -> service.heartbeat(null, "worker"));
        assertThrows(IllegalArgumentException.class, () -> service.fail(claim(0), "worker", null));
        verifyNoInteractions(repository);
    }

    @Test
    void retryDelayGrowsAndStopsAtFifteenMinutes() {
        for (int retry : List.of(0, 1, 2, 3, 5, 9)) {
            var claim = claim(retry);
            when(repository.fail(eq(claim), eq("worker"), eq(ProductIndexFailure.INDEX_UNAVAILABLE),
                    any(), any())).thenReturn(true);
            service.fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE);
            var now = ArgumentCaptor.forClass(LocalDateTime.class);
            var next = ArgumentCaptor.forClass(LocalDateTime.class);
            verify(repository).fail(eq(claim), eq("worker"), eq(ProductIndexFailure.INDEX_UNAVAILABLE),
                    now.capture(), next.capture());
            assertEquals(Math.min(900, 30L << Math.min(retry, 5)),
                    Duration.between(now.getValue(), next.getValue()).toSeconds());
        }
    }

    @Test
    void staleLeaseFailsWithoutPretendingOperationSucceeded() {
        assertThrows(IllegalStateException.class, () -> service.heartbeat(claim(0), "worker"));
        assertThrows(IllegalStateException.class,
                () -> service.fail(claim(0), "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
    }

    private ProductOutboxClaim claim(int retry) {
        return new ProductOutboxClaim(1, "EVENT", 2, 3, 4, "PRODUCT_UPSERT", retry,
                "lease-token", LocalDateTime.of(2026, 10, 12, 12, 0));
    }
}
