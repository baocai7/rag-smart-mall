package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.api.ProductScopedIndexRepairController;
import com.example.smartmall.search.application.ProductRebuildService;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;

class ProductScopedIndexRepairControllerTests {
    final ProductRebuildService service=mock(ProductRebuildService.class);
    final ProductScopedIndexRepairController controller=new ProductScopedIndexRepairController(service);
    final String request="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":10,\"maxEmbeddingCalls\":1,\"confirmation\":\"REPAIR\"}";
    final String publication="{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH_REPAIR\"}";
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1"," 1","1.0","9223372036854775808"})
    void canonicalPathProductIsRequired(String product){
        assertThatThrownBy(()->controller.request(product,new LinkedMultiValueMap<>(),request)).isInstanceOf(ApiException.class);verifyNoInteractions(service);
    }
    @Test void pathProductIsTheOnlyRepairTargetAndResponseIsNoStore(){
        var response=controller.request("100",new LinkedMultiValueMap<>(),request);
        assertThat(response.getStatusCode().value()).isEqualTo(202);assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        verify(service).requestScopedRepair(argThat(c->c.productId()==100&&c.maxEmbeddingCalls()==1&&c.maxProducts()==10));
    }
    @Test void bodyCannotOverrideProductOrNamespace(){
        for(String field:new String[]{"productId","namespace"}){
            String body=request.substring(0,request.length()-1)+",\""+field+"\":\"101\"}";
            assertThatThrownBy(()->controller.request("100",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        }verifyNoInteractions(service);
    }
    @Test void duplicateTrailingAndWrongTypedBudgetAreRejected(){
        for(String body:new String[]{request.replace("\"REPAIR\"","\"REPAIR\",\"confirmation\":\"REPAIR\""),request+" {}",
                request.replace("\"maxEmbeddingCalls\":1","\"maxEmbeddingCalls\":\"1\""),request.replace("\"maxEmbeddingCalls\":1","\"maxEmbeddingCalls\":5")})
            assertThatThrownBy(()->controller.request("100",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void genericFullPublicationConfirmationCannotBeUsedHere(){
        assertThatThrownBy(()->controller.publish("100","10",new LinkedMultiValueMap<>(),publication.replace("PUBLISH_REPAIR","PUBLISH"))).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void exactRepairPublicationAndCancellationKeepBothPathIdentities(){
        assertThat(controller.publish("100","10",new LinkedMultiValueMap<>(),publication).getStatusCode().value()).isEqualTo(202);
        verify(service).requestRepairPublication(eq(100L),eq(10L),argThat(c->c.sourceGeneration()==1&&c.targetGeneration()==2));
        assertThat(controller.cancel("100","10",new LinkedMultiValueMap<>(),"{\"confirmed\":true}").getStatusCode().value()).isEqualTo(200);
        verify(service).cancelRepair(100,10);
    }
    @Test void cancellationMustBeExplicitAndClosed(){
        for(String body:new String[]{"{}","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":true,\"productId\":\"101\"}"})
            assertThatThrownBy(()->controller.cancel("100","10",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void historyIsKeysetBoundedAndRejectsDuplicateOrUnknownFilters(){
        var query=new LinkedMultiValueMap<String,String>();query.add("cursor","10");query.add("limit","20");
        controller.list("100",query);verify(service).listRepairs(100,10L,20);
        query.add("limit","1");assertThatThrownBy(()->controller.list("100",query)).isInstanceOf(ApiException.class);
        var extra=new LinkedMultiValueMap<String,String>();extra.add("productId","101");assertThatThrownBy(()->controller.list("100",extra)).isInstanceOf(ApiException.class);
    }
    @Test void detailAndPreviewCannotReceiveQueryScope(){
        var query=new LinkedMultiValueMap<String,String>();query.add("generation","99");
        assertThatThrownBy(()->controller.preview("100",query)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->controller.detail("100","10",query)).isInstanceOf(ApiException.class);verifyNoInteractions(service);
    }
}
