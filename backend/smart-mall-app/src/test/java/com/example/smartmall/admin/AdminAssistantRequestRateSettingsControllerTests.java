package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminAssistantRequestRateSettingsController;
import com.example.smartmall.admin.application.AssistantRequestRateSettingsService;
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminAssistantRequestRateSettingsControllerTests {
    final AssistantRequestRateSettingsService service=mock(AssistantRequestRateSettingsService.class);
    final AdminAssistantRequestRateSettingsController controller=new AdminAssistantRequestRateSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedTypedBodyCallsServiceAndDisablesCaching() {
        String body="{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":100000}";
        var result=controller.publish(empty,body);verify(service).publish(0,new AssistantRequestRateLimits(1,100000));
        assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    @Test void malformedDuplicateExtraAndNonIntegerBodiesAreRejected() {
        for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2} {}",
                "{\"confirmed\":true,\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                "{\"confirmed\":false,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                "{\"confirmed\":\"true\",\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0.0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":\"1\",\"userRequestsPerHour\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":-1,\"userRequestsPerHour\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2,\"configKey\":\"other\"}","{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":0,\"userRequestsPerHour\":100}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":2,\"userRequestsPerHour\":2}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":10001,\"userRequestsPerHour\":20000}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":100001}"," ".repeat(1025)))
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
        assertThat(AdminAssistantRequestRateSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");
    }
}
