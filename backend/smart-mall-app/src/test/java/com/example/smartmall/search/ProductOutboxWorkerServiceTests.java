package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot;
import com.example.smartmall.search.application.ProductIndexingService;
import com.example.smartmall.search.application.ProductOutboxCompletionService;
import com.example.smartmall.search.application.ProductOutboxLeaseService;
import com.example.smartmall.search.application.ProductOutboxWorkerService;
import com.example.smartmall.search.domain.ProductIndexExecutionException;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProductOutboxWorkerServiceTests {
    private final CatalogProductIndexQueryService catalog = mock(CatalogProductIndexQueryService.class);
    private final ProductOutboxLeaseService leases = mock(ProductOutboxLeaseService.class);
    private final ProductIndexingService indexing = mock(ProductIndexingService.class);
    private final ProductOutboxCompletionService completion = mock(ProductOutboxCompletionService.class);
    private final ProductOutboxWorkerService worker = new ProductOutboxWorkerService(catalog, leases, indexing, completion);
    private final ProductOutboxClaim claim = new ProductOutboxClaim(1, "EVENT", 2, 3, 4, "PRODUCT_UPSERT", 0,
            "token", LocalDateTime.of(2026, 10, 12, 12, 0));

    @Test
    void projectsCurrentCatalogVersionInsteadOfStaleEventPayload() {
        var current = new CatalogProductProjectionSnapshot(3, 7, Optional.empty());
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(7, WriteOutcome.APPLIED));
        assertEquals(ProductOutboxWorkerService.Status.CONFIRMED, worker.process(claim, "worker").status());
        verify(leases).heartbeat(claim, "worker");
        verify(completion).confirm(claim, "worker", 7, WriteOutcome.APPLIED);
    }

    @Test
    void quotaFailureRecordsOnlyTypedFailureAndNeverConfirmsSuccess() {
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        when(indexing.write(current)).thenThrow(new ProductIndexExecutionException(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
        assertEquals(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED, worker.process(claim, "worker").failure());
        verify(leases).fail(claim, "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED);
        verify(completion, never()).confirm(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @Test
    void missingOrOlderCatalogStateNeverWritesEs() {
        when(catalog.snapshot(3)).thenReturn(Optional.empty());
        assertEquals(ProductOutboxWorkerService.Status.FAILURE_RECORDED, worker.process(claim, "worker").status());
        when(catalog.snapshot(3)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(3, 2, Optional.empty())));
        assertEquals(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT, worker.process(claim, "worker").failure());
        verify(indexing, never()).write(any());
    }

    @Test
    void lostLeaseDuringCompletionPropagatesWithoutFalseFailureAcknowledgement() {
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(4, WriteOutcome.REPLAYED));
        org.mockito.Mockito.doThrow(new IllegalStateException("lease lost"))
                .when(completion).confirm(claim, "worker", 4, WriteOutcome.REPLAYED);
        assertThrows(IllegalStateException.class, () -> worker.process(claim, "worker"));
        verify(leases, never()).fail(any(), any(), any());
    }

    @Test
    void lostLeaseAfterEsReadBackPreventsMysqlConfirmation() {
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(4, WriteOutcome.APPLIED));
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        assertThrows(IllegalStateException.class, () -> worker.process(claim, "worker", () -> {
            if (checks.incrementAndGet() == 3) throw new IllegalStateException("lease lost after ES");
        }));
        verify(indexing).write(current);
        verify(completion, never()).confirm(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        verify(leases, never()).fail(any(), any(), any());
    }
}
