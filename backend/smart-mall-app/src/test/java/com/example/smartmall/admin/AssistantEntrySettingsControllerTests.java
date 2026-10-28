package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.api.*;
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.model.AssistantEntryFlags;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.LinkedMultiValueMap;

class AssistantEntrySettingsControllerTests {
    final AssistantEntrySettingsService service=mock(AssistantEntrySettingsService.class);
    final AdminAssistantEntrySettingsController admin=new AdminAssistantEntrySettingsController(service);
    final AssistantCapabilitiesController publicApi=new AssistantCapabilitiesController(service);
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    final String valid="{\"confirmed\":true,\"expectedVersion\":0,\"aiChat\":false,\"aiGuide\":true,\"guestAiChat\":false}";
    @Test void explicitBooleansPublishWithNoStore(){assertThat(admin.publish(empty,valid).getHeaders().getCacheControl()).contains("no-store");verify(service).publish(0,new AssistantEntryFlags(false,true,false));}
    @Test void wrongTypesDuplicatesTrailingAndExtraFieldsAreRejected(){for(String body:List.of("null","[]","{}",valid+" {}",valid.replace("\"confirmed\":true","\"confirmed\":false"),valid.replace("\"confirmed\":true","\"confirmed\":\"true\""),valid.replace("\"aiChat\":false","\"aiChat\":0"),valid.replace("\"guestAiChat\":false","\"guestAiChat\":\"false\""),valid.replace("{","{\"role\":\"PLATFORM_ADMIN\","),valid.replace("{","{\"confirmed\":true,")," ".repeat(513)))assertThatThrownBy(()->admin.publish(empty,body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void bothPublicAndPrivateQueriesAreRejected(){var q=new LinkedMultiValueMap<String,String>();q.add("configKey","other");assertThatThrownBy(()->publicApi.read(q)).isInstanceOf(ApiException.class);assertThatThrownBy(()->admin.read(q)).isInstanceOf(ApiException.class);assertThatThrownBy(()->admin.publish(q,valid)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    @Test void publicProjectionExposesOnlyTheThreeFlagsWithoutManagement(){var f=new AssistantEntryFlags(false,true,false);when(service.capabilities()).thenReturn(f);var r=publicApi.read(empty);assertThat(r.getBody().data()).isEqualTo(f);assertThat(r.getHeaders().getCacheControl()).contains("no-store");verify(service).capabilities();verify(service,never()).read();assertThat(publicApi.getClass().getAnnotation(PreAuthorize.class)).isNull();}
    @Test void managementNeedsConfigPermission(){assertThat(AdminAssistantEntrySettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");assertThat(admin.read(empty).getHeaders().getCacheControl()).contains("no-store");}
}
