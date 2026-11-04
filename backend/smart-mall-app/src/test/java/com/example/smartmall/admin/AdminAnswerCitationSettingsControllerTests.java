package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminAnswerCitationSettingsController;
import com.example.smartmall.admin.application.AnswerCitationSettingsService;
import com.example.smartmall.shared.model.AnswerCitationLimit;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminAnswerCitationSettingsControllerTests {
    final AnswerCitationSettingsService service=mock(AnswerCitationSettingsService.class);
    final AdminAnswerCitationSettingsController controller=new AdminAnswerCitationSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedBodyAcceptsTenAndDisablesCaching(){
        var result=controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":10}");
        verify(service).publish(0,new AnswerCitationLimit(10));assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    @Test void malformedDuplicateExtraTrailingAndWrongTypesNeverReachService(){
        for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":1} {}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":1,\"maxCitations\":2}",
                "{\"confirmed\":false,\"expectedVersion\":0,\"maxCitations\":1}","{\"confirmed\":\"true\",\"expectedVersion\":0,\"maxCitations\":1}",
                "{\"confirmed\":true,\"expectedVersion\":0.0,\"maxCitations\":1}","{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":1.0}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":\"1\"}","{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":0}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":11}","{\"confirmed\":true,\"expectedVersion\":0,\"maxCitations\":1,\"key\":\"other\"}"," ".repeat(1025)))
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void queryScopesAreNeverAccepted(){var query=new LinkedMultiValueMap<String,String>();query.add("key","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void readIsNoStoreAndRequiresConfigManage(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();assertThat(AdminAnswerCitationSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
}
