package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProductOutboxJobSchedulerTests {
    @Test
    void pollsOneAtATimeWithUniqueOwnersAndBoundedJobs() {
        var leases = mock(ProductOutboxLeaseService.class);
        var executor = mock(ProductOutboxJobExecutor.class);
        var first = claim(1);
        var second = claim(2);
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of(first), List.of(second), List.of(claim(3)));
        new ProductOutboxJobScheduler(leases, executor,
                new ProductOutboxWorkerProperties(true, 2, 5000, 0, 20000, Duration.ofMinutes(5))).poll();
        var owners = ArgumentCaptor.forClass(String.class);
        verify(leases, times(2)).claim(owners.capture(), eq(1));
        assertThat(owners.getAllValues()).doesNotHaveDuplicates().allMatch(value -> value.startsWith("product-"));
        verify(executor).execute(first, owners.getAllValues().getFirst());
        verify(executor).execute(second, owners.getAllValues().getLast());
        verifyNoMoreInteractions(executor);
    }

    @Test
    void stopsAtEmptyQueueAndRejectsUnsafeTimingSettings() {
        var leases = mock(ProductOutboxLeaseService.class);
        var executor = mock(ProductOutboxJobExecutor.class);
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of());
        new ProductOutboxJobScheduler(leases, executor, new ProductOutboxWorkerProperties()).poll();
        verify(leases).claim(anyString(), eq(1));
        verifyNoInteractions(executor);
        assertThatThrownBy(() -> new ProductOutboxWorkerProperties(true, 1, 1000, 0, 30000,
                Duration.ofMinutes(5))).isInstanceOf(IllegalArgumentException.class);
    }

    static ProductOutboxClaim claim(long id) {
        return new ProductOutboxClaim(id, "event-" + id, id + 100, 3, 4, "PRODUCT_UPSERT", 0,
                "token-" + id, LocalDateTime.now().plusMinutes(1));
    }
}
