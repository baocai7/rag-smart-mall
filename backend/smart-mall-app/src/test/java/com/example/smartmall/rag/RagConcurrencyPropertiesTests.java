// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入被测 RAG 协作者或数据模型 RagConcurrencyProperties。
import com.example.smartmall.rag.application.RagConcurrencyProperties;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 所有者与模型并发配置的默认值及边界测试。
class RagConcurrencyPropertiesTests {

    @Test
    // 验证默认用户和模型并发上限采用有限且保守的配置。
    void usesConservativeOwnerAndModelDefaults() {
        // 检查new RagConcurrencyProperties(0, 0, 0)；接下来的断言核对精确值、顺序或可用性。
        assertThat(new RagConcurrencyProperties(0, 0, 0))
                // 要求前述实际结果等于 显式构造的 RagConcurrencyProperties 业务基准。
                .isEqualTo(new RagConcurrencyProperties(1, 1, 2));
    }

    @Test
    // 验证并发配置拒绝零、负数和超过允许范围的上限。
    void rejectsUnboundedOrNonPositiveLimits() {
        // 验证非法参数不能构造领域类型 RagConcurrencyProperties；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new RagConcurrencyProperties(65, 1, 2))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 RagConcurrencyProperties；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new RagConcurrencyProperties(1, 1, 129))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 RagConcurrencyProperties；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new RagConcurrencyProperties(-1, 1, 2))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }
}
