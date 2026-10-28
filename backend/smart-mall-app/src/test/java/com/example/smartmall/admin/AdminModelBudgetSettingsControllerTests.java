package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminModelBudgetSettingsController;
import com.example.smartmall.admin.application.ModelBudgetSettingsService;
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminModelBudgetSettingsControllerTests {
    final ModelBudgetSettingsService service=mock(ModelBudgetSettingsService.class);
    final AdminModelBudgetSettingsController controller=new AdminModelBudgetSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedTypedBodyCallsServiceAndDisablesCaching() {
        String body="{\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":0,\"embeddingCalls\":1000000}";
        var result=controller.publish(empty,body);verify(service).publish(0,new ModelCallBudgetLimits(0,1000000));
        assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    @Test void malformedDuplicateExtraAndNonIntegerBodiesAreRejected() {
        for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":1,\"embeddingCalls\":2} {}",
                "{\"confirmed\":true,\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":1,\"embeddingCalls\":2}",
                "{\"confirmed\":false,\"expectedVersion\":0,\"chatCalls\":1,\"embeddingCalls\":2}",
                "{\"confirmed\":\"true\",\"expectedVersion\":0,\"chatCalls\":1,\"embeddingCalls\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0.0,\"chatCalls\":1,\"embeddingCalls\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":\"1\",\"embeddingCalls\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":-1,\"embeddingCalls\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"chatCalls\":1,\"embeddingCalls\":2,\"configKey\":\"other\"}"," ".repeat(1025)))
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void queryScopesAreNeverAccepted() {
        var query=new LinkedMultiValueMap<String,String>();query.add("userId","7");
        assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);
    }
    @Test void readIsNoStoreAndMethodPermissionIsConfigManage() {
        assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();
        assertThat(AdminModelBudgetSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");
    }
}
