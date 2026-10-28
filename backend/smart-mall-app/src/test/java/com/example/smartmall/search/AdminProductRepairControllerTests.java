package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.api.AdminProductRepairController;
import com.example.smartmall.search.application.ProductRebuildService;
import com.example.smartmall.shared.error.ApiException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;

class AdminProductRepairControllerTests {
    final ProductRebuildService service=mock(ProductRebuildService.class);
    final AdminProductRepairController controller=new AdminProductRepairController(service);
    static final String VALID="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"productId\":\"100\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":12,\"maxEmbeddingCalls\":3,\"confirmation\":\"REPAIR\"}";
    @Test void strictRepairRejectsModelExpansionCoercionDuplicatesAndChangedConfirmation(){
        for(String body:List.of(VALID+" {}",VALID.replace("\"100\"","100"),VALID.replace("\"100\"","\"0100\""),VALID.replace("\"maxEmbeddingCalls\":3","\"maxEmbeddingCalls\":5"),VALID.replace("REPAIR","REBUILD"),VALID.replace("\"productId\":\"100\"","\"productId\":\"100\",\"productId\":\"100\"")))
            assertThatThrownBy(()->controller.request(new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void canonicalRepairIsAcceptedWithoutCache(){var response=controller.request(new LinkedMultiValueMap<>(),VALID);assertThat(response.getStatusCode().value()).isEqualTo(202);assertThat(response.getHeaders().getCacheControl()).contains("no-store");verify(service).requestRepair(argThat(c->c.productId()==100&&c.maxEmbeddingCalls()==3));}
    @Test void previewRequiresExactlyOneCanonicalProduct(){for(String value:List.of("0","01","9223372036854775808","")){var q=new LinkedMultiValueMap<String,String>();q.add("productId",value);assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);}var q=new LinkedMultiValueMap<String,String>();q.add("productId","100");q.add("productId","200");assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
}
