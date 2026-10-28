package com.example.smartmall.search;

import static com.example.smartmall.search.ProductRebuildFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
class ProductRebuildLeaseServiceTests {
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);final ProductRebuildLeaseService leases=new ProductRebuildLeaseService(repo,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));final ProductRebuildClaim claim=claim();
    @BeforeEach void setup(){when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(claim.job()));when(repo.mayManage(7)).thenReturn(true);}
    @Test void eachClaimUsesFreshTokenAndSixtySecondLease(){when(repo.claim(eq(NS),eq("worker"),anyString(),eq(NOW),eq(NOW.plusSeconds(60)))).thenReturn(Optional.of(claim));leases.claim(NS,"worker");leases.claim(NS,"worker");var token=ArgumentCaptor.forClass(String.class);verify(repo,times(2)).claim(eq(NS),eq("worker"),token.capture(),eq(NOW),eq(NOW.plusSeconds(60)));assertThat(token.getAllValues().get(0)).isNotEqualTo(token.getAllValues().get(1));token.getAllValues().forEach(t->assertThat(UUID.fromString(t).toString()).isEqualTo(t));}
    @Test void callReservationCommitsBeforeRemoteBoundary(){assertThat(leases.reserve(claim,100,3)).isTrue();verify(repo).reserveEmbeddingCalls(10,3,NOW);verify(repo,never()).checkpoint(anyLong(),anyLong(),anyLong(),any());}
    @Test void insufficientCallBudgetTerminatesWithoutAnotherReservation(){when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(0,1,0,10,3)));assertThat(leases.reserve(claim,100,3)).isFalse();verify(repo).terminate(NS,10,ProductRebuildFailure.EMBEDDING_LIMIT_REACHED,"FAILED",NOW);verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    @Test void productLimitAlsoAppliesToZeroCostTombstone(){when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(1,0,100,1,3)));assertThat(leases.reserve(claim,200,0)).isFalse();verify(repo).terminate(NS,10,ProductRebuildFailure.PRODUCT_LIMIT_REACHED,"FAILED",NOW);}
    @Test void tombstoneWithinLimitSpendsNoEmbeddingReservation(){assertThat(leases.reserve(claim,100,0)).isTrue();verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    @Test void permissionRevocationStopsBothNewCostAndReadyTransition(){when(repo.mayManage(7)).thenReturn(false);assertThat(leases.reserve(claim,100,3)).isFalse();assertThat(leases.release(claim,true)).isFalse();verify(repo,times(2)).terminate(NS,10,ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",NOW);verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());verify(repo,never()).release(anyLong(),anyBoolean(),any());}
    @Test void canceledOrExpiredClaimCannotCheckpointOrFailAnotherState(){when(repo.lockOwned(claim,NOW)).thenReturn(Optional.empty());assertThat(leases.checkpoint(claim,100,4)).isFalse();assertThat(leases.fail(claim,ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE)).isFalse();verify(repo,never()).checkpoint(anyLong(),anyLong(),anyLong(),any());verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());}
    @Test void nonAdvancingCursorFailsBeforeNewCost(){when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(1,3,100,10,12)));assertThatThrownBy(()->leases.reserve(claim,100,3)).isInstanceOf(IllegalStateException.class);verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    @Test void operatorPermissionAllowsOnlyPersistedRepairReservationAndReady(){
        when(repo.mayManage(7)).thenReturn(false);when(repo.mayRepair(7)).thenReturn(true);
        assertThat(leases.reserve(claim,100,3)).isFalse();
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(repair(claim.job(),100)));
        assertThat(leases.reserve(claim,100,3)).isTrue();assertThat(leases.release(claim,true)).isTrue();
    }
    @Test void revokedOperatorStopsRepairBeforeNewModelReservation(){
        when(repo.mayManage(7)).thenReturn(false);when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(repair(claim.job(),100)));
        assertThat(leases.reserve(claim,100,3)).isFalse();assertThat(leases.release(claim,true)).isFalse();
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());
    }
}
