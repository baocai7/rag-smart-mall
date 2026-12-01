// 声明AssistantEntry所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.*;
// 引入 AssistantEntrySettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 AssistantEntryFlags：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.AssistantEntryFlags;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 LinkedMultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.LinkedMultiValueMap;

// 覆盖AssistantEntry的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AssistantEntrySettingsControllerTests {
    // 创建AI 助手入口开关配置应用服务的模拟对象，用于隔离依赖并控制测试输入。
    final AssistantEntrySettingsService service=mock(AssistantEntrySettingsService.class);
    // 取得AI 助手入口开关配置对象，保存为admin供后续使用。
    final AdminAssistantEntrySettingsController admin=new AdminAssistantEntrySettingsController(service);
    // 取得AI 助手可用能力对象，保存为publicApi供后续使用。
    final AssistantCapabilitiesController publicApi=new AssistantCapabilitiesController(service);
    // 取得LinkedMultiValueMap对象，保存为empty供后续使用。
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    // 取得约定的文本或状态常量，保存为valid供后续使用。
    final String valid="{\"confirmed\":true,\"expectedVersion\":0,\"aiChat\":false,\"aiGuide\":true,\"guestAiChat\":false}";
    // 验证成功响应显式禁止缓存敏感管理数据。
    @Test void explicitBooleansPublishWithNoStore(){assertThat(admin.publish(empty,valid).getHeaders().getCacheControl()).contains("no-store");verify(service).publish(0,new AssistantEntryFlags(false,true,false));}
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    @Test void wrongTypesDuplicatesTrailingAndExtraFieldsAreRejected(){for(String body:List.of("null","[]","{}",valid+" {}",valid.replace("\"confirmed\":true","\"confirmed\":false"),valid.replace("\"confirmed\":true","\"confirmed\":\"true\""),valid.replace("\"aiChat\":false","\"aiChat\":0"),valid.replace("\"guestAiChat\":false","\"guestAiChat\":\"false\""),valid.replace("{","{\"role\":\"PLATFORM_ADMIN\","),valid.replace("{","{\"confirmed\":true,")," ".repeat(513)))assertThatThrownBy(()->admin.publish(empty,body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    // 回归场景 bothPublicAndPrivateQueriesAreRejected：确认被禁止的依赖调用没有发生；验证约定的异常类型。
    @Test void bothPublicAndPrivateQueriesAreRejected(){var q=new LinkedMultiValueMap<String,String>();q.add("configKey","other");assertThatThrownBy(()->publicApi.read(q)).isInstanceOf(ApiException.class);assertThatThrownBy(()->admin.read(q)).isInstanceOf(ApiException.class);assertThatThrownBy(()->admin.publish(q,valid)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void publicProjectionExposesOnlyTheThreeFlagsWithoutManagement(){var f=new AssistantEntryFlags(false,true,false);when(service.capabilities()).thenReturn(f);var r=publicApi.read(empty);assertThat(r.getBody().data()).isEqualTo(f);assertThat(r.getHeaders().getCacheControl()).contains("no-store");verify(service).capabilities();verify(service,never()).read();assertThat(publicApi.getClass().getAnnotation(PreAuthorize.class)).isNull();}
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void managementNeedsConfigPermission(){assertThat(AdminAssistantEntrySettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");assertThat(admin.read(empty).getHeaders().getCacheControl()).contains("no-store");}
}
