package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.trade.application.*;
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderTimeoutJobTests {
    final Instant now=Instant.parse("2026-10-30T12:00:00Z");
    final OrderLifecycleRepository repository=mock(OrderLifecycleRepository.class);
    final OrderLifecycleService lifecycle=mock(OrderLifecycleService.class);
    final OrderPaymentRetentionProvider retention=mock(OrderPaymentRetentionProvider.class);
    final OrderTimeoutJob job=new OrderTimeoutJob(Clock.fixed(now,ZoneOffset.UTC),repository,lifecycle,
            new OrderTimeoutProperties(true,Duration.ofMinutes(30),20),retention);

    @Test void eachBatchCapturesOnePolicyAndUsesIdenticalCutoffForEveryOrder() {
        when(retention.current()).thenReturn(new OrderPaymentRetention(5),new OrderPaymentRetention(120));
        Instant cutoff=now.minus(Duration.ofMinutes(5));
        when(repository.findExpiredPendingOrderIds(cutoff,20)).thenReturn(List.of(1L,2L));
        job.cancelExpiredOrders();
        verify(retention,times(1)).current();verify(lifecycle).expirePending(1,cutoff);verify(lifecycle).expirePending(2,cutoff);
        verify(lifecycle,never()).expirePending(anyLong(),eq(now.minus(Duration.ofMinutes(30))));
    }
    @Test void nextBatchObservesPublishedLongerRetention() {
        when(retention.current()).thenReturn(new OrderPaymentRetention(5),new OrderPaymentRetention(120));
        job.cancelExpiredOrders();job.cancelExpiredOrders();
        verify(repository).findExpiredPendingOrderIds(now.minus(Duration.ofMinutes(5)),20);
        verify(repository).findExpiredPendingOrderIds(now.minus(Duration.ofMinutes(120)),20);
    }
    @Test void configurationFailureStopsBeforeAnyOrderSelectionOrCancellation() {
        when(retention.current()).thenThrow(new IllegalStateException("synthetic configuration unavailable"));
        assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(repository,lifecycle);
    }
    @Test void oneOrderFailureDoesNotChangeTheCapturedPolicyOrStopRemainingOrders() {
        when(retention.current()).thenReturn(new OrderPaymentRetention(30));Instant cutoff=now.minus(Duration.ofMinutes(30));
        when(repository.findExpiredPendingOrderIds(cutoff,20)).thenReturn(List.of(1L,2L,3L));
        when(lifecycle.expirePending(1,cutoff)).thenThrow(new IllegalStateException("synthetic row failure"));
        when(lifecycle.expirePending(2,cutoff)).thenReturn(false);when(lifecycle.expirePending(3,cutoff)).thenReturn(true);
        assertThatCode(job::cancelExpiredOrders).doesNotThrowAnyException();
        verify(retention,times(1)).current();verify(lifecycle).expirePending(3,cutoff);
    }
}
