// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入被测 RAG 协作者或数据模型 RagIntentRouter。
import com.example.smartmall.rag.application.RagIntentRouter;
// 引入被测 RAG 协作者或数据模型 RagIntent。
import com.example.smartmall.rag.domain.RagIntent;
// 引入被测 RAG 协作者或数据模型 RagRiskLevel。
import com.example.smartmall.rag.domain.RagRiskLevel;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 本地意图识别、风险分级、实时工具需求和商品编号解析测试。
class RagIntentRouterTests {

    // 保留本地意图路由器，识别风险、认证与实时工具需求，由初始化方法重新创建。
    private RagIntentRouter router;

    @BeforeEach
    // 重新创建模拟仓储与被测服务，并固定时间或身份，让各测试相互独立。
    void setUp() {
        // 重新安排当前测试变量，构造下一组输入或比对基准。
        router = new RagIntentRouter();
    }

    @Test
    // 验证导购偏好续聊不必重复搜索关键词，同时不能覆盖知识、订单、写操作等敏感路由。
    void guidePreferenceContinuationsDoNotRequireARepeatedSearchKeywordOrBypassSensitiveRoutes() {
        // 检查判断当前非敏感路由是否可作为导购偏好续聊；本地识别意图、风险、商品限定及实时工具要求后的结果应为真。
        for(String text:java.util.List.of("预算80到120元，通勤","继续","颜色黑色"))assertThat(router.plansGuide(text,router.route(text,null,false))).isTrue();
        // 检查判断当前非敏感路由是否可作为导购偏好续聊；本地识别意图、风险、商品限定及实时工具要求后的结果应为假。
        for(String text:java.util.List.of("保修是什么","如何使用说明书","取消订单","我的订单","现在库存多少"))assertThat(router.plansGuide(text,router.route(text,null,true))).isFalse();
    }

    @Test
    // 验证知识问题本地识别为低风险知识路由，并规范化显式商品编号。
    void routesKnowledgeAndExtractsProductIdWithoutProvider() {
        // 保存 result：本地识别意图、风险、商品限定及实时工具要求，供后续比较真实结果。
        var result = router.route("商品编号：00042 的保修期和参数是什么？", null, false);

        // 检查本地识别出的业务意图应等于 RagIntent.KNOWLEDGE。
        assertThat(result.intent()).isEqualTo(RagIntent.KNOWLEDGE);
        // 检查路由风险等级应等于 RagRiskLevel.LOW。
        assertThat(result.risk()).isEqualTo(RagRiskLevel.LOW);
        // 检查限定的商品编号应等于 "42"。
        assertThat(result.productId()).isEqualTo("42");
        // 检查当前身份是否允许执行该路由应为真。
        assertThat(result.allowed()).isTrue();
        // 检查是否需要调用实时业务工具应为假。
        assertThat(result.requiresRealtimeTool()).isFalse();
    }

    @Test
    // 验证普通搜索无需登录，混合实时信息问题要求认证且标记需调用实时工具。
    void routesSearchAsLowRiskAndMixedRealtimeAsAuthenticated() {
        // 保存 search：本地识别意图、风险、商品限定及实时工具要求，供后续比较真实结果。
        var search = router.route("帮我找适合通勤的耳机", null, false);
        // 检查本地识别出的业务意图应等于 RagIntent.SEARCH。
        assertThat(search.intent()).isEqualTo(RagIntent.SEARCH);
        // 检查是否必须登录应为假。
        assertThat(search.requiresAuthentication()).isFalse();

        // 准备同时包含知识与实时库存问题的混合路由结果。
        var mixed = router.route("商品 ID=42 现在有货吗，和参数怎么对比？", null, false);
        // 检查本地识别出的业务意图应等于 RagIntent.MIXED。
        assertThat(mixed.intent()).isEqualTo(RagIntent.MIXED);
        // 检查路由风险等级应等于 RagRiskLevel.AUTHENTICATED。
        assertThat(mixed.risk()).isEqualTo(RagRiskLevel.AUTHENTICATED);
        // 检查是否需要调用实时业务工具应为真。
        assertThat(mixed.requiresRealtimeTool()).isTrue();
        // 检查当前身份是否允许执行该路由应为假。
        assertThat(mixed.allowed()).isFalse();

        // 检查当前身份是否允许执行该路由应为真。
        assertThat(router.route("商品 ID=42 现在有货吗，和参数怎么对比？", null, true).allowed()).isTrue();

        // 准备识别到实时商品意图但未猜测商品编号的路由结果。
        var realtimeWithoutProduct = router.route("现在还有库存吗？", null, true);
        // 检查本地识别出的业务意图应等于 RagIntent.REALTIME_PRODUCT。
        assertThat(realtimeWithoutProduct.intent()).isEqualTo(RagIntent.REALTIME_PRODUCT);
        // 检查限定的商品编号应为空。
        assertThat(realtimeWithoutProduct.productId()).isNull();
        // 检查是否需要调用实时业务工具应为真。
        assertThat(realtimeWithoutProduct.requiresRealtimeTool()).isTrue();
    }

    @Test
    // 验证订单和物流查询在路由阶段标记认证与归属检查要求。
    void routesOrdersAndDeliveryBehindOwnerCheck() {
        // 准备跨依赖调用顺序校验器，用于证明检查先于模型或限流扣减。
        var order = router.route("查询我的订单状态", null, false);
        // 检查本地识别出的业务意图应等于 RagIntent.ORDER。
        assertThat(order.intent()).isEqualTo(RagIntent.ORDER);
        // 检查是否必须登录应为真。
        assertThat(order.requiresAuthentication()).isTrue();
        // 检查当前身份是否允许执行该路由应为假。
        assertThat(order.allowed()).isFalse();

        // 准备需要认证与实时工具的物流路由结果。
        var delivery = router.route("我的快递到哪了", null, true);
        // 检查本地识别出的业务意图应等于 RagIntent.DELIVERY。
        assertThat(delivery.intent()).isEqualTo(RagIntent.DELIVERY);
        // 检查是否需要调用实时业务工具应为真。
        assertThat(delivery.requiresRealtimeTool()).isTrue();
        // 检查当前身份是否允许执行该路由应为真。
        assertThat(delivery.allowed()).isTrue();
    }

    @Test
    // 验证支付下单等高风险写操作与转人工请求不能交给模型直接执行。
    void rejectsHighRiskWritesAndEscalatesHumanRequests() {
        // 准备支付或下单等高风险写请求的路由结果。
        var payment = router.route("帮我支付并下单", null, true);
        // 检查本地识别出的业务意图应等于 RagIntent.HUMAN。
        assertThat(payment.intent()).isEqualTo(RagIntent.HUMAN);
        // 检查路由风险等级应等于 RagRiskLevel.HIGH。
        assertThat(payment.risk()).isEqualTo(RagRiskLevel.HIGH);
        // 检查当前身份是否允许执行该路由应为假。
        assertThat(payment.allowed()).isFalse();

        // 准备明确要求转人工客服的路由结果。
        var human = router.route("请转人工客服", null, false);
        // 检查本地识别出的业务意图应等于 RagIntent.HUMAN。
        assertThat(human.intent()).isEqualTo(RagIntent.HUMAN);
        // 检查当前身份是否允许执行该路由应为假。
        assertThat(human.allowed()).isFalse();
        // 检查是否必须登录应为真。
        assertThat(human.requiresAuthentication()).isTrue();
    }

    @Test
    // 验证接口显式商品编号优先于文本解析结果，非法编号被拒绝。
    void explicitProductIdWinsAndInvalidIdsAreRejected() {
        // 保存 result：本地识别意图、风险、商品限定及实时工具要求，供后续比较真实结果。
        var result = router.route("参数是什么", "00099", false);
        // 检查限定的商品编号应等于 "99"。
        assertThat(result.productId()).isEqualTo("99");

        // 验证本地识别意图、风险、商品限定及实时工具要求必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> router.route("参数是什么", "0", false))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.VALIDATION_FAILED。
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        // 验证本地识别意图、风险、商品限定及实时工具要求必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> router.route("参数是什么", "42.0", false))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
    }

    @Test
    // 验证消息长度受限，未带明确商品标识的数字不会被猜成商品编号。
    void validatesMessageLengthAndDoesNotGuessUnlabeledNumbersAsProducts() {
        // 保存 result：本地识别意图、风险、商品限定及实时工具要求，供后续比较真实结果。
        var result = router.route("编号 42 的参数是什么", null, false);
        // 检查限定的商品编号应为空。
        assertThat(result.productId()).isNull();
        // 验证本地识别意图、风险、商品限定及实时工具要求必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> router.route("x".repeat(4001), null, false))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
    }
}
