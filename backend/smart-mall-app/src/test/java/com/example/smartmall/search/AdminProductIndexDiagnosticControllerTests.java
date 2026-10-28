package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.api.AdminProductIndexDiagnosticController;
import com.example.smartmall.search.application.ProductIndexDiagnosticService;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.util.LinkedMultiValueMap;

class AdminProductIndexDiagnosticControllerTests {
    final ProductIndexDiagnosticService service=mock(ProductIndexDiagnosticService.class);
    final AdminProductIndexDiagnosticController controller=new AdminProductIndexDiagnosticController(service);
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1"," 1","1.0","9223372036854775808","abc"})
    void rejectsNoncanonicalIdentity(String id) {
        assertThatThrownBy(()->controller.read(id,new LinkedMultiValueMap<>())).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void rejectsAllScopeOverrides() {
        var query=new LinkedMultiValueMap<String,String>();query.add("namespace","other");
        assertThatThrownBy(()->controller.read("12",query)).isInstanceOf(ApiException.class);verifyNoInteractions(service);
    }
    @Test void successfulResponseCannotBeCached() {
        var response=controller.read("12",new LinkedMultiValueMap<>());
        assertThat(response.getStatusCode().value()).isEqualTo(200);assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        verify(service).read(12);
    }
}
