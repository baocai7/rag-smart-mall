package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.api.AdminProductIndexCleanupController;
import com.example.smartmall.search.application.ProductIndexCleanupService;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import java.util.*;

class AdminProductIndexCleanupControllerTests {
    final ProductIndexCleanupService service=mock(ProductIndexCleanupService.class);
    final AdminProductIndexCleanupController controller=new AdminProductIndexCleanupController(service);
    @Test void defaultAndCanonicalPageAreForwardedWithNoStore(){assertThat(controller.preview(new LinkedMultiValueMap<>()).getHeaders().getCacheControl()).contains("no-store");verify(service).preview(null,10);var q=new LinkedMultiValueMap<String,String>();q.add("cursor","7");q.add("limit","20");controller.preview(q);verify(service).preview(7L,20);}
    @Test void unknownDuplicateUnboundedAndNoncanonicalQueriesFailBeforeService(){for(String value:List.of("0","01","21","-1","9223372036854775808","1.0")){var q=new LinkedMultiValueMap<String,String>();q.add("limit",value);assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);}var q=new LinkedMultiValueMap<String,String>();q.add("cursor","1");q.add("cursor","2");assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);q.clear();q.add("namespace","other");assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
}
