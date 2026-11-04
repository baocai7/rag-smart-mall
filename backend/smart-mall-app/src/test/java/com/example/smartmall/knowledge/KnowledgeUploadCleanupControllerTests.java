package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.api.AdminKnowledgeUploadCleanupController;
import com.example.smartmall.knowledge.application.OwnedKnowledgeUploadCleanupService;
import com.example.smartmall.shared.error.*;
import org.springframework.util.LinkedMultiValueMap;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.util.stream.Stream;

class KnowledgeUploadCleanupControllerTests {
    static final String HASH="a".repeat(64),BODY="{\"fingerprint\":\""+HASH+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\"}";
    final OwnedKnowledgeUploadCleanupService service=mock(OwnedKnowledgeUploadCleanupService.class);
    final AdminKnowledgeUploadCleanupController controller=new AdminKnowledgeUploadCleanupController(service);
    @Test void confirmedClosedRequestReturnsNoStore(){var response=controller.cleanup("1",new LinkedMultiValueMap<>(),BODY);assertThat(response.getStatusCode().value()).isEqualTo(200);assertThat(response.getHeaders().getCacheControl()).contains("no-store");verify(service).cleanup(1,HASH);}
    @ParameterizedTest @MethodSource("invalidBodies")
    void rejectsAmbiguousOrExtendedDestructivePayloads(String body){invalid(()->controller.cleanup("1",new LinkedMultiValueMap<>(),body));verifyNoInteractions(service);}
    static Stream<String> invalidBodies(){return Stream.of("{}","[]",BODY+" {}",BODY.replace("}",",\"actorId\":\"7\"}"),BODY.replace("\"fingerprint\":", "\"fingerprint\":\""+HASH+"\",\"fingerprint\":"),BODY.replace("DELETE_UNREGISTERED_UPLOAD","DELETE"),BODY.replace("\"DELETE_UNREGISTERED_UPLOAD\"","true"),BODY.replace("\""+HASH+"\"","null"),BODY.replace(HASH,"b".repeat(63)),BODY.replace(HASH,"A".repeat(64)));}
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1","9223372036854775808","18446744073709551615"})
    void rejectsNoncanonicalOrOverflowIds(String id){invalid(()->controller.detail(id,new LinkedMultiValueMap<>()));invalid(()->controller.cleanup(id,new LinkedMultiValueMap<>(),BODY));verifyNoInteractions(service);}
    @Test void noClientBucketOrOwnerOverrides(){var query=new LinkedMultiValueMap<String,String>();query.add("bucket","synthetic");invalid(()->controller.detail("1",query));invalid(()->controller.cleanup("1",query,BODY));invalid(()->controller.list(query));verifyNoInteractions(service);}
    @Test void boundedKeysetQueryRejectsDuplicateLimit(){var query=new LinkedMultiValueMap<String,String>();query.add("limit","10");query.add("limit","20");invalid(()->controller.list(query));verifyNoInteractions(service);}
    @ParameterizedTest @ValueSource(strings={"0","21","invalid"})
    void boundsListPage(String limit){var query=new LinkedMultiValueMap<String,String>();query.add("limit",limit);invalid(()->controller.list(query));verifyNoInteractions(service);}
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action){assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));}
}
