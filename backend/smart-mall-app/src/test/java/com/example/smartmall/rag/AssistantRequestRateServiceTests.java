package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
import com.example.smartmall.rag.application.AssistantRequestRateService;
import com.example.smartmall.rag.domain.AssistantRequestRateStore;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.security.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.*;

class AssistantRequestRateServiceTests {
    final AssistantRequestRateLimitsProvider limits=mock(AssistantRequestRateLimitsProvider.class);
    final AssistantRequestRateStore store=mock(AssistantRequestRateStore.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final AssistantRequestFingerprintService fingerprints=mock(AssistantRequestFingerprintService.class);
    final AssistantRequestRateService service=new AssistantRequestRateService(limits,store,principals,fingerprints);

    @BeforeEach void defaults(){when(limits.current()).thenReturn(new AssistantRequestRateLimits(20,100));when(principals.current()).thenReturn(Optional.empty());when(fingerprints.forGuestPeer(anyString())).thenAnswer(i->String.format("%064x",i.<String>getArgument(0).hashCode() & 0xffffffffL));when(fingerprints.forUser(anyLong())).thenAnswer(i->String.format("%064x",i.<Long>getArgument(0)));}
    void user(long id){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(id,Set.of("CUSTOMER"),Set.of())));}
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void guestIdentityUsesOnlyThePeerAndHmacDigest() {
        service.check("203.0.113.7");service.check("203.0.113.7");service.check("203.0.113.8");
        var keys=ArgumentCaptor.forClass(String.class);verify(store,times(3)).consume(keys.capture(),eq(20));
        assertThat(keys.getAllValues().get(0)).isEqualTo(keys.getAllValues().get(1)).isNotEqualTo(keys.getAllValues().get(2));
        assertThat(keys.getAllValues()).allSatisfy(k->assertThat(k).matches("[a-f0-9]{64}").doesNotContain("203.0.113"));
        verify(fingerprints,times(2)).forGuestPeer("203.0.113.7");
    }
    @Test void sameAccountSharesItsLimitAcrossDifferentPeersAndAccountsRemainSeparate() {
        user(7);service.check("203.0.113.7");service.check("203.0.113.8");user(8);service.check("203.0.113.7");
        var keys=ArgumentCaptor.forClass(String.class);verify(store,times(3)).consume(keys.capture(),eq(100));
        assertThat(keys.getAllValues().get(0)).isEqualTo(keys.getAllValues().get(1)).isNotEqualTo(keys.getAllValues().get(2));
        verify(fingerprints,times(2)).forUser(7);
    }
    @Test void guestAndUserNamespacesDoNotShareACounter() {
        service.check("7");user(7);service.check("7");
        var keys=ArgumentCaptor.forClass(String.class);verify(store).consume(keys.capture(),eq(20));verify(store).consume(keys.capture(),eq(100));
        assertThat(keys.getAllValues().get(0)).isNotEqualTo(keys.getAllValues().get(1));
    }
    @Test void eachRequestReadsOneCurrentLimitBeforeAdmission() {
        when(limits.current()).thenReturn(new AssistantRequestRateLimits(2,3),new AssistantRequestRateLimits(4,5));
        service.check("203.0.113.7");service.check("203.0.113.7");
        var order=inOrder(limits,store);order.verify(limits).current();order.verify(store).consume(anyString(),eq(2));order.verify(limits).current();order.verify(store).consume(anyString(),eq(4));
        verify(limits,times(2)).current();
    }
    @Test void configurationFailureNeverUsesDefaultsOrChargesRedis() {
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        unavailable(()->service.check("203.0.113.7"));verifyNoInteractions(store,principals,fingerprints);
    }
    @Test void invalidGuestPeerFailsClosedWithoutHashOrLedger() {
        for(String peer:Arrays.asList(null,"","203.0.113.7,203.0.113.8","bad peer","x".repeat(129)))unavailable(()->service.check(peer));
        verifyNoInteractions(store,fingerprints);
    }
    @Test void anInvalidAuthenticatedPrincipalCannotFallBackToGuest() {
        user(0);assertThatThrownBy(()->service.check("203.0.113.7")).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(store,fingerprints);
    }
    @Test void missingOrIncorrectDigestNeverBecomesARedisKey() {
        doReturn(null,"a".repeat(63),"A".repeat(64)).when(fingerprints).forGuestPeer(anyString());
        for(int n=0;n<3;n++)unavailable(()->service.check("203.0.113.7"));verifyNoInteractions(store);
    }
    @Test void rateRejectionPreservesTheOriginalRetryAfter() {
        var limited=new RateLimitException(173);doThrow(limited).when(store).consume(anyString(),anyInt());
        assertThatThrownBy(()->service.check("203.0.113.7")).isSameAs(limited);assertThat(limited.retryAfterSeconds()).isEqualTo(173);
    }
    @Test void unexpectedDependencyErrorsAreMasked() {
        doThrow(new IllegalStateException("synthetic-private-redis-address")).when(store).consume(anyString(),anyInt());
        assertThatThrownBy(()->service.check("203.0.113.7")).isInstanceOf(ApiException.class).hasMessageNotContaining("synthetic-private-redis-address");
    }
    @Test void rateConsumptionCannotJoinABusinessTransaction()throws Exception {
        assertThat(AssistantRequestRateService.class.getMethod("check",String.class).getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.NEVER);
    }
}
