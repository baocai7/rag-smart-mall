package com.example.smartmall.file;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.api.AdminFailedMediaRecoveryController;
import com.example.smartmall.file.application.*;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
class AdminFailedMediaRecoveryControllerTests {
    final OwnedFailedMediaRecoveryService service=mock(OwnedFailedMediaRecoveryService.class);
    final AdminFailedMediaRecoveryController controller=new AdminFailedMediaRecoveryController(service);
    @Test void onlyLiteralTrueSingleFieldJsonIsAccepted(){
        for(String body:new String[]{"{}","[]","null","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":1}","{\"confirmed\":true,\"creatorId\":9}","{\"confirmed\":true,\"confirmed\":true}","{\"confirmed\":true} {}","x"})assertThatThrownBy(()->controller.recover("1",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        verifyNoInteractions(service);
    }
    @Test void nonCanonicalOrOutOfRangeIdsAreRejected(){for(String id:new String[]{"0","-1","01","+1","9223372036854775808","1.0"})assertThatThrownBy(()->controller.recover(id,new LinkedMultiValueMap<>(),"{\"confirmed\":true}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void callerScopeCannotBePassedInQuery(){var query=new LinkedMultiValueMap<String,String>();query.add("creatorId","7");assertThatThrownBy(()->controller.recover("1",query,"{\"confirmed\":true}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void receiptHasNoStorageIdentityAndIsNotCached(){when(service.recover(1,true)).thenReturn(FailedProductMediaRecoveryService.Result.DELETED);var response=controller.recover("1",new LinkedMultiValueMap<>(),"{\"confirmed\":true}");assertThat(response.getHeaders().getCacheControl()).contains("no-store");assertThat(response.getBody().data()).isEqualTo(new AdminFailedMediaRecoveryController.Receipt("1","DELETED"));verify(service).recover(1,true);}
}
