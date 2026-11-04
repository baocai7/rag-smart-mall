package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminOrderPaymentRetentionSettingsController;
import com.example.smartmall.admin.application.OrderPaymentRetentionSettingsService;
import com.example.smartmall.shared.model.OrderPaymentRetention;
import com.example.smartmall.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminOrderPaymentRetentionSettingsControllerTests {
    final OrderPaymentRetentionSettingsService service=mock(OrderPaymentRetentionSettingsService.class);
    final AdminOrderPaymentRetentionSettingsController controller=new AdminOrderPaymentRetentionSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedBodyAcceptsOneHundredTwentyAndDisablesCaching(){
        var result=controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":120}");
        verify(service).publish(0,new OrderPaymentRetention(120));assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    @Test void malformedDuplicateExtraTrailingAndWrongTypesNeverReachService(){
        for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":5} {}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":5,\"orderRetentionMinutes\":6}",
                "{\"confirmed\":false,\"expectedVersion\":0,\"orderRetentionMinutes\":5}","{\"confirmed\":\"true\",\"expectedVersion\":0,\"orderRetentionMinutes\":5}",
                "{\"confirmed\":true,\"expectedVersion\":0.0,\"orderRetentionMinutes\":5}","{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":5.0}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":\"1\"}","{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":4}",
                "{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":121}","{\"confirmed\":true,\"expectedVersion\":0,\"orderRetentionMinutes\":5,\"key\":\"other\"}"," ".repeat(1025)))
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void queryScopesAreNeverAccepted(){var query=new LinkedMultiValueMap<String,String>();query.add("key","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void readIsNoStoreAndRequiresConfigManage(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();assertThat(AdminOrderPaymentRetentionSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
}
