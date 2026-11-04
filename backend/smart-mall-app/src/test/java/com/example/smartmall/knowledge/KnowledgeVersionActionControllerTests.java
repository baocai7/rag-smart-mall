package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.api.AdminKnowledgeVersionActionController;
import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.test.KnowledgeActionPayloads;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.util.*;

class KnowledgeVersionActionControllerTests {
    final KnowledgeVersionPublicationService service=mock(KnowledgeVersionPublicationService.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final CurrentPrincipal actor=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("knowledge:manage"));
    final AdminKnowledgeVersionActionController controller=new AdminKnowledgeVersionActionController(service,principals);
    static final ObjectMapper JSON=new ObjectMapper();
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    void closedPayloadReachesServiceWithBoundConsentAndNoStore(String action)throws Exception {
        when(principals.current()).thenReturn(Optional.of(actor));var payload=KnowledgeActionPayloads.body("2",action,4);
        if(action.equals("rollback"))payload.put("reason","  Synthetic rollback reason  ");
        var consent=new KnowledgeVersionActionConsent(2,4,KnowledgeVersionActionConsent.Operation.valueOf(action.toUpperCase(Locale.ROOT)),payload.get("confirmation").toString(),action.equals("rollback")?"Synthetic rollback reason":null);
        var result=new KnowledgeVersionActionResult(2,3,action.equals("disable")?"DISABLED":"ACTIVE",5,null);
        if(action.equals("disable"))when(service.disable(2,4,actor,consent)).thenReturn(result);else when(service.publish(2,4,actor,action.equals("rollback"),consent)).thenReturn(result);
        var response=call(action,"2",new LinkedMultiValueMap<>(),JSON.writeValueAsString(payload));
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");assertThat(response.getBody().data().versionId()).isEqualTo("2");
        if(action.equals("disable"))verify(service).disable(2,4,actor,consent);else verify(service).publish(2,4,actor,action.equals("rollback"),consent);
    }
    static Stream<Arguments> invalidBodies(){
        var rows=new ArrayList<Arguments>();
        for(String action:List.of("publish","rollback","disable")){
            String confirm=action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:2:4";String tail=action.equals("rollback")?",\"reason\":\"Synthetic reason\"":"";
            for(String token:List.of("null","\"4\"","4.0","-1","2147483647","true"))rows.add(Arguments.of(action,"{\"expectedSourceVersion\":"+token+",\"confirmation\":\""+confirm+"\""+tail+"}"));
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4}"));
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\"wrong\""+tail+"}"));
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+"}"));
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+",\"actor\":7}"));
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+"} {}"));
        }
        rows.add(Arguments.of("rollback","{\"expectedSourceVersion\":4,\"confirmation\":\"ROLLBACK_KNOWLEDGE_VERSION:2:4\",\"reason\":null}"));return rows.stream();
    }
    @ParameterizedTest(name="invalid-contract[{index}]") @MethodSource("invalidBodies")
    void invalidInputStopsBeforeService(String action,String body){invalid(()->call(action,"2",new LinkedMultiValueMap<>(),body));verifyNoInteractions(service);}
    @ParameterizedTest @ValueSource(strings={"0","-1","01","+2","9223372036854775808","18446744073709551615"})
    void noncanonicalTargetIsRejected(String id)throws Exception {invalid(()->call("publish",id,new LinkedMultiValueMap<>(),JSON.writeValueAsString(KnowledgeActionPayloads.body("2","publish",4))));verifyNoInteractions(service);}
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    void queryCannotOverrideConfirmedTarget(String action)throws Exception {var query=new LinkedMultiValueMap<String,String>();query.add("reason","override");invalid(()->call(action,"2",query,JSON.writeValueAsString(KnowledgeActionPayloads.body("2",action,4))));verifyNoInteractions(service);}
    org.springframework.http.ResponseEntity<com.example.smartmall.shared.api.ApiResponse<com.example.smartmall.knowledge.api.KnowledgeVersionActionResponse>> call(String action,String id,MultiValueMap<String,String> query,String body){return switch(action){case "publish"->controller.publish(id,query,body);case "rollback"->controller.rollback(id,query,body);default->controller.disable(id,query,body);};}
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));}
}
