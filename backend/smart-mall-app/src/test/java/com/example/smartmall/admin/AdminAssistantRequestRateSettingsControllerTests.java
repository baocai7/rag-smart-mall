// 声明AssistantRequestRate所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 AdminAssistantRequestRateSettingsController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminAssistantRequestRateSettingsController;
// 引入 AssistantRequestRateSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AssistantRequestRateSettingsService;
// 引入 AssistantRequestRateLimits：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 LinkedMultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.LinkedMultiValueMap;

// 覆盖AssistantRequestRate的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminAssistantRequestRateSettingsControllerTests {
    // 创建AI 助手请求频率配置应用服务的模拟对象，用于隔离依赖并控制测试输入。
    final AssistantRequestRateSettingsService service=mock(AssistantRequestRateSettingsService.class);
    // 取得AI 助手请求频率配置对象，保存为controller供后续使用。
    final AdminAssistantRequestRateSettingsController controller=new AdminAssistantRequestRateSettingsController(service);
    // 取得LinkedMultiValueMap对象，保存为empty供后续使用。
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    // 验证合法类型化请求只在确认语正确时调用服务，响应禁止缓存。
    @Test void exactConfirmedTypedBodyCallsServiceAndDisablesCaching() {
        // 取得约定的文本或状态常量，保存为body供后续使用。
        String body="{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":100000}";
        // 取得AssistantRequestRateLimits对象，保存为本次处理结果供后续使用。
        var result=controller.publish(empty,body);verify(service).publish(0,new AssistantRequestRateLimits(1,100000));
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    // 验证损坏、重复、额外字段或非整数请求体均被拒绝。
    @Test void malformedDuplicateExtraAndNonIntegerBodiesAreRejected() {
        // 逐项处理当前集合中的元素，使每条记录遵循相同业务规则。
        for(String body:List.of("null","[]","{}","{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2} {}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":false,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":\"true\",\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"expectedVersion\":0.0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":\"1\",\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":-1,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":2,\"configKey\":\"other\"}","{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":0,\"userRequestsPerHour\":100}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":2,\"userRequestsPerHour\":2}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":10001,\"userRequestsPerHour\":20000}",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"confirmed\":true,\"expectedVersion\":0,\"guestRequestsPerHour\":1,\"userRequestsPerHour\":100001}"," ".repeat(1025)))
            // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(service);
    }
    // 验证配置接口拒绝附加查询参数，避免出现未定义作用域。
    @Test void queryScopesAreNeverAccepted() {
        // 取得LinkedMultiValueMap对象，保存为已校验的查询条件供后续使用。
        var query=new LinkedMultiValueMap<String,String>();query.add("userId","7");
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);
    }
    // 验证读取响应禁止缓存，方法声明配置管理权限。
    @Test void readIsNoStoreAndMethodPermissionIsConfigManage() {
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();
        // 断言实际值等于预期 "hasAuthority('config:manage')"，核对当前场景的业务结果。
        assertThat(AdminAssistantRequestRateSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");
    }
}
