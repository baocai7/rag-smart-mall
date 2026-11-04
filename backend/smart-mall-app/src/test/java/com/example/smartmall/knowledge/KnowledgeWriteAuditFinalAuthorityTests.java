package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;

class KnowledgeWriteAuditFinalAuthorityTests {
    enum Write { CREATE, METADATA, PRODUCT_BINDING, DISABLE, RETRY }

    @ParameterizedTest @EnumSource(Write.class)
    void revocationDuringAuditPreventsSuccess(Write write) {
        var fixture=new Fixture(write);fixture.afterAudit=()->fixture.allowed.set(false);
        expect(fixture,ErrorCode.ACCESS_DENIED);
    }

    @ParameterizedTest @EnumSource(Write.class)
    void changedIdentityDuringAuditPreventsSuccess(Write write) {
        var fixture=new Fixture(write);fixture.afterAudit=()->fixture.actor.set(8);
        expect(fixture,ErrorCode.ACCESS_DENIED);
    }

    @ParameterizedTest @EnumSource(Write.class)
    void finalAuthorizationFailureIsSanitizedDependencyFailure(Write write) {
        var fixture=new Fixture(write);fixture.afterAudit=()->fixture.broken.set(true);
        expect(fixture,ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    private void expect(Fixture fixture,ErrorCode code) {
        assertThatThrownBy(fixture::invoke).isInstanceOf(ApiException.class).satisfies(error->{
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });
        assertThat(fixture.audits.get()).isEqualTo(1);
    }

    static class Fixture {
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        final AtomicLong actor=new AtomicLong(7);
        final AtomicInteger audits=new AtomicInteger();
        Runnable afterAudit=()->{};
        final Write write;
        final KnowledgeSourceWriteService sources;
        final KnowledgeIndexJobQueryService jobs;
        Fixture(Write write) {
            this.write=write;
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            var sourceRepository=mock(KnowledgeSourceWriteRepository.class);
            when(sourceRepository.findById(anyLong())).thenReturn(new KnowledgeSourceSummary(1,"SOURCE",null,"FAQ","Title",null,"ENABLED",0,0,null,null));
            when(sourceRepository.productAvailable(anyLong())).thenReturn(true);
            when(sourceRepository.updateProduct(anyLong(),any(),anyInt())).thenReturn(true);
            when(sourceRepository.updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt())).thenReturn(true);
            when(sourceRepository.updateStatus(anyLong(),anyString(),anyInt())).thenReturn(true);
            doAnswer(inv->{recorded();return null;}).when(sourceRepository).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
            sources=new KnowledgeSourceWriteService(sourceRepository,authorization,new TraceIdGenerator(),Clock.systemUTC());
            var repository=mock(KnowledgeIndexJobRepository.class);
            when(repository.mayManage(anyLong())).thenAnswer(inv->mayManage());
            when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
            when(repository.scheduleRetry(anyLong(),anyInt(),any())).thenReturn(true);
            doAnswer(inv->{recorded();return null;}).when(repository).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
            jobs=new KnowledgeIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.systemUTC());
        }
        boolean mayManage(){if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");return allowed.get();}
        void recorded(){audits.incrementAndGet();afterAudit.run();}
        void invoke() {
            switch(write) {
                case CREATE -> sources.create("NEW_SOURCE",null,"FAQ","Title",null);
                case METADATA -> sources.updateMetadata(1,"FAQ","Updated",null,0);
                case PRODUCT_BINDING -> sources.updateProduct(1,"2",0);
                case DISABLE -> sources.updateStatus(1,"DISABLED",0);
                case RETRY -> jobs.retry("1");
            }
        }
    }
}
