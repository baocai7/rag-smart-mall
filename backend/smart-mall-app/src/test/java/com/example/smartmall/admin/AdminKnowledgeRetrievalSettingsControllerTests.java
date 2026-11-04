package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminKnowledgeRetrievalSettingsController;
import com.example.smartmall.admin.application.KnowledgeRetrievalSettingsService;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminKnowledgeRetrievalSettingsControllerTests {
    final KnowledgeRetrievalSettingsService service=mock(KnowledgeRetrievalSettingsService.class);
    final AdminKnowledgeRetrievalSettingsController controller=new AdminKnowledgeRetrievalSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedBodyAcceptsTenAndDisablesCaching(){
        var result=controller.publish(empty,"{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":10,\"knnTopK\":10}");
        verify(service).publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),10,10));assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    @Test void malformedDuplicateExtraTrailingAndWrongTypesNeverReachService(){
        for(String body:List.of("null","[]","{}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10} {}",
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"bm25TopK\":2,\"knnTopK\":10}",
                "{\"similarityThreshold\":0.72,\"confirmed\":false,\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":\"true\",\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10}",
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0.0,\"bm25TopK\":1,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1.0,\"knnTopK\":10}",
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":\"1\",\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":0,\"knnTopK\":10}",
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":11,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"key\":\"other\",\"knnTopK\":10}"," ".repeat(1025)))
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void queryScopesAreNeverAccepted(){var query=new LinkedMultiValueMap<String,String>();query.add("key","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void readIsNoStoreAndRequiresConfigManage(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();assertThat(AdminKnowledgeRetrievalSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
    @Test void thresholdPrecisionIsValidatedBeforeAnyBinaryFloatRounding(){for(String value:List.of("-0.1","1.1","0.72000000000000001","1e-1000","\"0.72\"","null"))assertThatThrownBy(()->controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"similarityThreshold\":"+value+",\"bm25TopK\":10,\"knnTopK\":10}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
}
