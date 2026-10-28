package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.AdminEmbeddingTimeoutSettingsController;
import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
import com.example.smartmall.shared.error.ApiException;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AdminEmbeddingTimeoutSettingsControllerTests {
    final EmbeddingTimeoutSettingsService service=mock(EmbeddingTimeoutSettingsService.class);
    final AdminEmbeddingTimeoutSettingsController controller=new AdminEmbeddingTimeoutSettingsController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    @Test void exactConfirmedIntegerBodyCallsService(){var response=controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}");verify(service).publish(0,3);assertThat(response.getHeaders().getCacheControl()).contains("no-store");}
    @Test void duplicatesTrailingUnknownAndWrongTypesAreRejected(){for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3} {}","{\"confirmed\":true,\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":false,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":\"true\",\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":true,\"expectedVersion\":0.0,\"requestTimeoutSeconds\":3}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":\"3\"}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3,\"url\":\"other\"}"," ".repeat(513)))assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void queryScopesAreRejected(){var query=new LinkedMultiValueMap<String,String>();query.add("configKey","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void readIsNoStoreAndConfigManageIsRequired(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");assertThat(AdminEmbeddingTimeoutSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
}
