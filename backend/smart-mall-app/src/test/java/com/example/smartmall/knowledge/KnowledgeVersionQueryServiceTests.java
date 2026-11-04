package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;

class KnowledgeVersionQueryServiceTests {
    final KnowledgeVersionRepository repository=mock(KnowledgeVersionRepository.class);
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    final KnowledgeVersionQueryService service=new KnowledgeVersionQueryService(repository,authorization);
    @Test void normalizesStatusAndKeepsBoundedDefaults(){when(repository.findPage(any())).thenReturn(new KnowledgeVersionPage(List.of(),0,1,20));service.list("12"," failed ",null,null);verify(repository).findPage(new KnowledgeVersionQuery(12,"FAILED",1,20));}
    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    void rejectsUnsupportedSourceId(String id){assertThatThrownBy(() -> service.list(id,null,null,null)).isInstanceOf(ApiException.class);verifyNoInteractions(repository,authorization);}
    @Test void currentAuthorityRequiredBeforeLookup(){when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));assertThatThrownBy(() -> service.list("12",null,null,null)).isInstanceOf(ApiException.class);verifyNoInteractions(repository);}
    @Test void dependencyFailureIsSanitized(){when(repository.findPage(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));assertThatThrownBy(() -> service.list("12",null,null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private SQL");}
    @Test void invalidStatusIsRejectedBeforeAuthorization(){invalid("12","UNKNOWN",null,null);}
    @Test void invalidPageIsRejectedBeforeAuthorization(){invalid("12",null,"0",null);}
    @Test void invalidSizeIsRejectedBeforeAuthorization(){invalid("12",null,null,"101");}
    @Test void missingSourceIdIsRejectedBeforeAuthorization(){invalid(null,null,null,null);}
    @Test void blankSourceIdIsRejectedBeforeAuthorization(){invalid(" ",null,null,null);}
    @Test void listThenCurrentGrantRevocationWithholdsPage(){
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        when(authorization.requireManager()).thenReturn(actor);
        when(repository.findPage(any())).thenAnswer(i->{
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return new KnowledgeVersionPage(List.of(),0,1,20);
        });
        assertThatThrownBy(()->service.list("12",null,null,null)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test void listThenIdentityChangeWithholdsPage(){
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        when(authorization.requireManager()).thenReturn(actor);
        when(repository.findPage(any())).thenAnswer(i->{
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return new KnowledgeVersionPage(List.of(),1,1,20);
        });
        assertThatThrownBy(()->service.list("12",null,null,null)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    private void invalid(String sourceId,String status,String page,String size){
        assertThatThrownBy(()->service.list(sourceId,status,page,size)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(repository,authorization);
    }
}
