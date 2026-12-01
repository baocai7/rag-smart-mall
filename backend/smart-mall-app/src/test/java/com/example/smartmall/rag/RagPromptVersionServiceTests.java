// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagPromptVersionService。
import com.example.smartmall.rag.application.RagPromptVersionService;
// 引入被测 RAG 协作者或数据模型 RagPromptVersion。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入被测 RAG 协作者或数据模型 RagPromptVersionRepository。
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
// 引入集合或工具类型 Optional，构造有界测试输入与结果。
import java.util.Optional;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 数据库活动购物提示词读取和缺失失败行为的测试。
class RagPromptVersionServiceTests {

    @Test
    // 验证购物 RAG 使用数据库当前活动提示词版本。
    void returnsDatabaseActiveShoppingPrompt() {
        // 模拟活动购物提示词仓储，隔离外部调用。
        RagPromptVersionRepository repository = mock(RagPromptVersionRepository.class);
        // 准备活动购物提示词版本，供仓储返回值比较。
        RagPromptVersion version = new RagPromptVersion(11L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 2,
                "approved prompt");
        // 准备模拟行为：查询指定模板唯一可用的活动提示词版本，不访问真实外部服务。
        when(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                // 让前述模拟依赖返回 Optional.of(version)，供被测流程继续检查。
                .thenReturn(Optional.of(version));

        // 检查new RagPromptVersionService(repository).activeShoppingRag()应与同一预期实例一致。
        assertThat(new RagPromptVersionService(repository).activeShoppingRag()).isSameAs(version);
    }

    @Test
    // 验证不存在活动购物提示词时直接报错，不能擅用备用版本。
    void failsClosedWhenNoActiveShoppingPromptExists() {
        // 模拟活动购物提示词仓储，隔离外部调用。
        RagPromptVersionRepository repository = mock(RagPromptVersionRepository.class);
        // 准备模拟行为：查询指定模板唯一可用的活动提示词版本，不访问真实外部服务。
        when(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                // 返回未匹配到会话、身份或版本的空结果，覆盖资源缺失分支。
                .thenReturn(Optional.empty());

        // 验证非法参数不能构造领域类型 RagPromptVersionService；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new RagPromptVersionService(repository).activeShoppingRag())
                // 要求前述实际结果异常类型为 IllegalStateException.class。
                .isInstanceOf(IllegalStateException.class)
                // 要求前述实际结果错误文本固定为 "Active shopping prompt is unavailable."。
                .hasMessage("Active shopping prompt is unavailable.");
    }
}
