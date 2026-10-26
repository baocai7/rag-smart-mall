package com.example.smartmall.file;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.api.AdminOwnedFailedMediaController;
import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import java.util.List;
class AdminOwnedFailedMediaControllerTests {
    final OwnedFailedMediaQueryService service=mock(OwnedFailedMediaQueryService.class);
    final AdminOwnedFailedMediaController controller=new AdminOwnedFailedMediaController(service);
    @Test void defaultPageIsBoundedAndNoStore(){when(service.list(1,10)).thenReturn(new OwnedFailedMediaQueryService.Page(1,10,0,List.of()));var response=controller.list(new LinkedMultiValueMap<>());assertThat(response.getHeaders().getCacheControl()).contains("no-store");verify(service).list(1,10);}
    @Test void arbitraryScopeCannotBeSelected(){for(String name:new String[]{"creatorId","userId","bucket","status","role"}){var q=new LinkedMultiValueMap<String,String>();q.add(name,"x");assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);}verifyNoInteractions(service);}
    @Test void duplicateEmptyNonCanonicalAndOverLimitAreRejected(){for(String value:new String[]{"","0","01","-1","201","1.0"," 1"}){var q=new LinkedMultiValueMap<String,String>();q.add("page",value);assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);}var q=new LinkedMultiValueMap<String,String>();q.add("size","51");assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);q.set("size","1");q.add("size","1");assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void maximumExplicitBoundsAreForwarded(){var q=new LinkedMultiValueMap<String,String>();q.add("page","200");q.add("size","50");when(service.list(200,50)).thenReturn(new OwnedFailedMediaQueryService.Page(200,50,0,List.of()));controller.list(q);verify(service).list(200,50);}
}
