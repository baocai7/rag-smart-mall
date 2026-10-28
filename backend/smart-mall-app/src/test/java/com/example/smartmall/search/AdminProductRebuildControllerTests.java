package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.api.AdminProductRebuildController;
import com.example.smartmall.search.application.ProductRebuildService;
import com.example.smartmall.shared.error.ApiException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;

class AdminProductRebuildControllerTests {
    final ProductRebuildService service=mock(ProductRebuildService.class);
    final AdminProductRebuildController controller=new AdminProductRebuildController(service);
    static final String VALID="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":12,\"maxEmbeddingCalls\":36,\"confirmation\":\"REBUILD\"}";
    LinkedMultiValueMap<String,String> empty(){return new LinkedMultiValueMap<>();}
    @Test void strictObjectRejectsDuplicatesUnknownFieldsAndTrailingValues(){for(String body:List.of("null","[]","{}",VALID+" {}",VALID.replace("\"maxProducts\":12","\"maxProducts\":12,\"maxProducts\":12"),VALID.replace("\"confirmation\":\"REBUILD\"","\"confirmation\":\"REBUILD\",\"namespace\":\"other\""),"x"))assertThatThrownBy(()->controller.request(empty(),body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void coercionOversizeAndNoncanonicalUuidAreRejected(){for(String body:List.of(VALID.replace(":12",":12.0"),VALID.replace(":12",":\"12\""),VALID.replace(":12",":2147483648"),VALID.replace("00000000-0000-0000-0000-000000000007","0-0-0-0-7"),VALID.replace("REBUILD","rebuild")," ".repeat(2049)))assertThatThrownBy(()->controller.request(empty(),body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void canonicalRequestIsAcceptedAndNotCached(){var response=controller.request(empty(),VALID);assertThat(response.getStatusCode().value()).isEqualTo(202);assertThat(response.getHeaders().getCacheControl()).contains("no-store");verify(service).request(argThat(c->c.requestId().toString().endsWith("000007")&&c.maxProducts()==12&&c.maxEmbeddingCalls()==36));}
    @Test void requestCannotOverrideScopeThroughQuery(){var query=empty();query.add("namespace","other");assertThatThrownBy(()->controller.request(query,VALID)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.preview(query)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void historyDefaultAndBoundedCursorAreForwarded(){controller.list(empty());verify(service).list(null,20);var query=empty();query.add("cursor","19");query.add("limit","50");var response=controller.list(query);verify(service).list(19L,50);assertThat(response.getHeaders().getCacheControl()).contains("no-store");}
    @Test void historyRejectsDuplicateEmptyUnknownAndNoncanonicalParameters(){for(String value:List.of("","0","01","+1","51","1.0")){var q=empty();q.add("limit",value);assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);}var duplicate=empty();duplicate.add("limit","1");duplicate.add("limit","2");assertThatThrownBy(()->controller.list(duplicate)).isInstanceOf(ApiException.class);var unknown=empty();unknown.add("status","READY");assertThatThrownBy(()->controller.list(unknown)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void canonicalPositiveIdsRequiredForEveryJobAction(){for(String id:List.of("0","01","-1","+1","9223372036854775808")){assertThatThrownBy(()->controller.detail(id,empty())).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.cancel(id,empty(),"{\"confirmed\":true}")).isInstanceOf(ApiException.class);}verifyNoInteractions(service);}
    @Test void cancellationNeedsOneLiteralTrueAndRejectsQuery(){for(String body:List.of("{}","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":true,\"confirmed\":true}"))assertThatThrownBy(()->controller.cancel("1",empty(),body)).isInstanceOf(ApiException.class);controller.cancel("1",empty(),"{\"confirmed\":true}");verify(service).cancel(1);}
    @Test void publicationIsAnIndependentExactConfirmation(){String body="{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH\"}";assertThatThrownBy(()->controller.publish("1",empty(),body.replace("PUBLISH","REBUILD"))).isInstanceOf(ApiException.class);assertThat(controller.publish("1",empty(),body).getStatusCode().value()).isEqualTo(202);verify(service).requestPublication(eq(1L),argThat(c->c.targetGeneration()==2));}
}
