package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GuideStateServiceTests {
    static final String NO="01M5N000000000000000000000",REV="00000000-0000-0000-0000-000000000001";
    final RagConversationRepository sessions=mock(RagConversationRepository.class);
    final GuideStateStore store=mock(GuideStateStore.class);
    final ConversationOwner owner=new ConversationOwner(7L,null);
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneOffset.UTC);
    final GuideTurnProjectionService projections=mock(GuideTurnProjectionService.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final GuideStateService service=new GuideStateService(sessions,store,new GuideStateProperties(null,null),clock,projections,principals);
    @BeforeEach void actor(){
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(7)).thenReturn(true);
    }
    GuideSlots slots(){return new GuideSlots("7",BigDecimal.ONE,BigDecimal.TEN,"commute",Map.of("color","black"),List.of("Excluded"),true);}
    void owned(int seconds){when(sessions.findOwnedActiveSessionForUpdate(NO,owner,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC)))
            .thenReturn(Optional.of(new ChatSession(1,NO,7L,null,"synthetic","ACTIVE",null,LocalDateTime.ofInstant(clock.instant().plusSeconds(seconds),ZoneOffset.UTC),0,null,null)));}
    void code(Runnable work,ErrorCode code){assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code));}

    @Test void schemaIsBoundedAndImmutable(){
        Map<String,String> mutable=new HashMap<>(Map.of("color","black"));
        var slots=new GuideSlots(null,null,null,null,mutable,List.of("x","x"),false);mutable.clear();
        assertThat(slots.specs()).containsEntry("color","black");assertThat(slots.excludeBrands()).containsExactly("x");
        assertThatThrownBy(()->new GuideSlots(null,BigDecimal.TEN,BigDecimal.ONE,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideSlots(null,null,null,null,Map.of("a.b","v"),null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideSlots(null,null,null,"private\ntext",null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideSlots("9999999999999999999",null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideStateProperties(Duration.ofSeconds(1),6)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideStateSnapshot(REV,6,slots,true)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void deniesMissingOwnerOrSessionBeforeTouchingRedis(){
        code(()->service.read(NO,null),ErrorCode.UNAUTHORIZED);
        code(()->service.read("invalid",owner),ErrorCode.VALIDATION_FAILED);
        code(()->service.read(NO,owner),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(store);
    }
    @Test void explicitSlotReplacementPreservesServerRoundAndCapsTtlAtSessionExpiry(){
        owned(5);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,3,GuideSlots.empty(),true));
        service.replaceSlots(NO,owner,REV,slots());
        verify(store).compareAndSet(1,owner,REV,slots(),3,Duration.ofSeconds(5));
    }
    @Test void staleOrMalformedRevisionCannotWriteOrReset(){
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,2,slots(),true));
        code(()->service.replaceSlots(NO,owner,null,slots()),ErrorCode.STATE_CONFLICT);
        code(()->service.reset(NO,owner,"not-a-revision"),ErrorCode.VALIDATION_FAILED);
        verify(store,never()).compareAndSet(anyLong(),any(),any(),any(),anyInt(),any());
    }
    @Test void resetWritesAnEmptyRevisionFenceAndMissingReadNeverRestoresHistory(){
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,5,slots(),true));
        service.reset(NO,owner,REV);verify(store).compareAndSet(1,owner,REV,GuideSlots.empty(),0,Duration.ofMinutes(30));
        when(store.read(1,owner)).thenReturn(GuideStateSnapshot.missing());assertThat(service.read(NO,owner)).isEqualTo(GuideStateSnapshot.missing());
        verify(sessions,never()).findOwnedMessages(any(),any(),anyInt(),any());
    }
    @Test void serverAdvanceIsBoundedAndDoesNotModifyStateAfterTheLimit(){
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,4,slots(),true));
        service.advance(NO,owner,REV,slots());verify(store).compareAndSet(1,owner,REV,slots(),5,Duration.ofMinutes(30));
        when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,5,slots(),true));
        code(()->service.advance(NO,owner,REV,slots()),ErrorCode.STATE_CONFLICT);
        verify(store,times(1)).compareAndSet(anyLong(),any(),any(),any(),anyInt(),any());
    }
    @Test void pendingProjectionFailureBlocksReadsAndMutationsBeforeStateAccess(){
        owned(3600);
        doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Synthetic projection failure")).when(projections).reconcile(any(),eq(owner));
        code(()->service.read(NO,owner),ErrorCode.DEPENDENCY_UNAVAILABLE);
        code(()->service.replaceSlots(NO,owner,REV,slots()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        code(()->service.reset(NO,owner,REV),ErrorCode.DEPENDENCY_UNAVAILABLE);
        code(()->service.advance(NO,owner,REV,slots()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verifyNoInteractions(store);
    }
}
