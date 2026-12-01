// 声明EmbeddingTimeout所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 AdminEmbeddingTimeoutSettingsController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminEmbeddingTimeoutSettingsController;
// 引入 EmbeddingTimeoutSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 LinkedMultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.LinkedMultiValueMap;

// 覆盖EmbeddingTimeout的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminEmbeddingTimeoutSettingsControllerTests {
    // 创建向量模型超时配置应用服务的模拟对象，用于隔离依赖并控制测试输入。
    final EmbeddingTimeoutSettingsService service=mock(EmbeddingTimeoutSettingsService.class);
    // 取得向量模型超时配置对象，保存为controller供后续使用。
    final AdminEmbeddingTimeoutSettingsController controller=new AdminEmbeddingTimeoutSettingsController(service);
    // 取得LinkedMultiValueMap对象，保存为empty供后续使用。
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    // 验证只将整数和正确确认语构成的请求交给发布服务。
    @Test void exactConfirmedIntegerBodyCallsService(){var response=controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}");verify(service).publish(0,3);assertThat(response.getHeaders().getCacheControl()).contains("no-store");}
    // 验证重复字段、尾随内容、未知字段和错误类型均被拒绝。
    @Test void duplicatesTrailingUnknownAndWrongTypesAreRejected(){for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3} {}","{\"confirmed\":true,\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":false,\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":\"true\",\"expectedVersion\":0,\"requestTimeoutSeconds\":3}","{\"confirmed\":true,\"expectedVersion\":0.0,\"requestTimeoutSeconds\":3}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":\"3\"}","{\"confirmed\":true,\"expectedVersion\":0,\"requestTimeoutSeconds\":3,\"url\":\"other\"}"," ".repeat(513)))assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    // 验证配置接口拒绝未定义的查询参数。
    @Test void queryScopesAreRejected(){var query=new LinkedMultiValueMap<String,String>();query.add("configKey","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    // 验证读取响应禁止缓存，并核对配置管理权限声明。
    @Test void readIsNoStoreAndConfigManageIsRequired(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");assertThat(AdminEmbeddingTimeoutSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
}
