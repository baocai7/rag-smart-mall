package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.search.application.ProductOutboxCompletionService;
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import com.example.smartmall.search.domain.ProductOutboxRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ProductOutboxCompletionServiceTests {
    private final ProductOutboxRepository repository = mock(ProductOutboxRepository.class);
    private final ProductSearchVersionService catalog = mock(ProductSearchVersionService.class);
    private final ProductOutboxCompletionService service = new ProductOutboxCompletionService(repository, catalog);
    private final ProductOutboxClaim claim = new ProductOutboxClaim(1, "EVENT", 2, 3, 4,
            "PRODUCT_UPSERT", 0, "token", LocalDateTime.of(2026, 10, 12, 12, 0));

    @Test
    void locksLeaseThenAcknowledgesCatalogThenCompletes() {
        owned();
        when(catalog.acknowledge(3, 4)).thenReturn(true);
        service.confirm(claim, " worker ", 4, WriteOutcome.APPLIED);
        var order = inOrder(repository, catalog);
        order.verify(repository).lockOwnedClaim(eq(claim), eq("worker"), any());
        order.verify(catalog).acknowledge(3, 4);
        order.verify(repository).complete(eq(claim), eq("worker"), any());
    }

    @Test
    void staleWriteCompletesWithoutInventingAConfirmedCatalogVersion() {
        owned();
        service.confirm(claim, "worker", 4, WriteOutcome.STALE);
        verifyNoInteractions(catalog);
        verify(repository).complete(eq(claim), eq("worker"), any());
    }

    @Test
    void rejectsOlderVersionAndInvalidResultsBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, "worker", 3, WriteOutcome.APPLIED));
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, "worker", 4, null));
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, " ", 4, WriteOutcome.APPLIED));
        assertThrows(IllegalArgumentException.class, () -> service.confirm(null, "worker", 4, WriteOutcome.APPLIED));
        verifyNoInteractions(repository, catalog);
    }

    @Test
    void staleLeaseCannotAcknowledgeCatalog() {
        assertThrows(IllegalStateException.class, () -> service.confirm(claim, "worker", 4, WriteOutcome.APPLIED));
        verifyNoInteractions(catalog);
    }

    @Test
    void impossibleCatalogVersionCannotCompleteTheJob() {
        when(repository.lockOwnedClaim(eq(claim), eq("worker"), any())).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> service.confirm(claim, "worker", 5, WriteOutcome.REPLAYED));
        verify(repository, org.mockito.Mockito.never()).complete(any(), any(), any());
    }

    private void owned() {
        when(repository.lockOwnedClaim(eq(claim), eq("worker"), any())).thenReturn(true);
        when(repository.complete(eq(claim), eq("worker"), any())).thenReturn(true);
    }
}
