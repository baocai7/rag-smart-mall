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

class KnowledgeReadFinalAuthorityTests {
    enum Read { SOURCE_LIST, SOURCE_DETAIL, VERSION_LIST, JOB_LIST, JOB_DETAIL }

    @ParameterizedTest @EnumSource(Read.class)
    void committedRevocationAfterDataReadWithholdsResult(Read read) {
        var fixture=new Fixture(read,false);
        fixture.afterRead=()->fixture.allowed.set(false);
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    @ParameterizedTest @EnumSource(Read.class)
    void differentCurrentIdentityAfterDataReadWithholdsResult(Read read) {
        var fixture=new Fixture(read,false);
        fixture.afterRead=()->fixture.actor.set(8);
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    @ParameterizedTest @EnumSource(Read.class)
    void finalAuthorizationDatabaseFailureIsDependencyFailure(Read read) {
        var fixture=new Fixture(read,false);
        fixture.afterRead=()->fixture.broken.set(true);
        expect(fixture::invoke,ErrorCode.DEPENDENCY_UNAVAILABLE);
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    @ParameterizedTest @EnumSource(value=Read.class,names={"SOURCE_DETAIL","JOB_DETAIL"})
    void finalRevocationAlsoPrecedesMissingTargetResponse(Read read) {
        var fixture=new Fixture(read,true);
        fixture.afterRead=()->fixture.allowed.set(false);
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    private static void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(error->{
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });
    }

    private static class Fixture {
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        final AtomicLong actor=new AtomicLong(7);
        final AtomicInteger reads=new AtomicInteger();
        Runnable afterRead=()->{};
        final Read read;
        final KnowledgeSourceQueryService sources;
        final KnowledgeVersionQueryService versions;
        final KnowledgeIndexJobQueryService jobs;
        Fixture(Read read,boolean missing) {
            this.read=read;
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            sources=new KnowledgeSourceQueryService(query->{observed();return new KnowledgeSourcePage(List.of(),0,1,20);},
                    id->{observed();return missing?null:new KnowledgeSourceSummary(1,"S",null,"FAQ","Private title",null,"ENABLED",0,1,1,null);},authorization);
            versions=new KnowledgeVersionQueryService(query->{observed();return new KnowledgeVersionPage(List.of(),0,1,20);},authorization);
            var repository=mock(KnowledgeIndexJobRepository.class);
            when(repository.mayManage(anyLong())).thenAnswer(inv->mayManage());
            when(repository.findPage(any())).thenAnswer(inv->{observed();return new KnowledgeIndexJobPage(List.of(),0,1,20);});
            when(repository.findDetail(anyLong())).thenAnswer(inv->{observed();return missing?null:new KnowledgeIndexJobSummary(1,"JOB",1,"PARSE","FAILED",0,0,3,null,null,null,null,null,null);});
            jobs=new KnowledgeIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.systemUTC());
        }
        boolean mayManage() {
            if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");
            return allowed.get();
        }
        void observed(){reads.incrementAndGet();afterRead.run();}
        void invoke() {
            switch(read) {
                case SOURCE_LIST -> sources.list(null,null,null,null);
                case SOURCE_DETAIL -> sources.detail("1");
                case VERSION_LIST -> versions.list("1",null,null,null);
                case JOB_LIST -> jobs.list(null,null,null,null,null);
                case JOB_DETAIL -> jobs.detail("1");
            }
        }
    }
}
