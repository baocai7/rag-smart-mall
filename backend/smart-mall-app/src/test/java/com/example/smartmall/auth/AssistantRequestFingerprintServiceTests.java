// 声明AI 助手请求的匿名身份指纹所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 AssistantRequestFingerprintService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 HmacSha256ValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.infrastructure.HmacSha256ValueHasher;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖AI 助手请求的匿名身份指纹的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AssistantRequestFingerprintServiceTests {
    // 验证真实 HMAC 指纹对相同输入稳定，不暴露原值，且用途前缀隔离不同身份域。
    @Test void realHmacIsDeterministicOpaqueAndPurposeSeparated(){
        // 取得Value对象，保存为敏感值摘要组件供后续使用。
        var hasher=new HmacSha256ValueHasher(Base64.getEncoder().encodeToString("synthetic-hourly-test-hmac-32-key!".getBytes(StandardCharsets.UTF_8)));
        // 取得AI 助手请求的匿名身份指纹对象，保存为本文件被测的应用服务供后续使用。
        var service=new AssistantRequestFingerprintService(hasher);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(service.forGuestPeer("203.0.113.7")).isEqualTo(service.forGuestPeer("203.0.113.7")).isNotEqualTo(service.forGuestPeer("203.0.113.8")).matches("[0-9a-f]{64}").doesNotContain("203.0.113.7");
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(service.forUser(7)).isEqualTo(service.forUser(7)).isNotEqualTo(service.forUser(8)).isNotEqualTo(service.forGuestPeer("7"));
    }
    // 验证摘要为空或长度错误时不能作为有效身份指纹公开。
    @Test void wrongLengthOrMissingDigestIsNeverExposedAsAFingerprint(){
        // 创建敏感值摘要组件的模拟对象，用于隔离依赖并控制测试输入。
        var hasher=mock(SensitiveValueHasher.class);var service=new AssistantRequestFingerprintService(hasher);
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(hasher.hash(anyString())).thenReturn(null,new byte[31],new byte[33]);
        // 逐项处理当前集合中的元素，使每条记录遵循相同业务规则。
        for(int i=0;i<3;i++)assertThatThrownBy(()->service.forUser(7)).isInstanceOf(IllegalStateException.class);
        // 核对依赖的调用次数，验证前置授权与返回前复核等流程均已执行。
        verify(hasher,times(3)).hash("assistant-hourly:user:7");
    }
}
