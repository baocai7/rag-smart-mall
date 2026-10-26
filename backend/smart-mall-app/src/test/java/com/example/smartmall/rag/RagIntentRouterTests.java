package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.rag.application.RagIntentRouter;
import com.example.smartmall.rag.domain.RagIntent;
import com.example.smartmall.rag.domain.RagRiskLevel;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RagIntentRouterTests {

    private RagIntentRouter router;

    @BeforeEach
    void setUp() {
        router = new RagIntentRouter();
    }

    @Test
    void guidePreferenceContinuationsDoNotRequireARepeatedSearchKeywordOrBypassSensitiveRoutes() {
        for(String text:java.util.List.of("预算80到120元，通勤","继续","颜色黑色"))assertThat(router.plansGuide(text,router.route(text,null,false))).isTrue();
        for(String text:java.util.List.of("保修是什么","如何使用说明书","取消订单","我的订单","现在库存多少"))assertThat(router.plansGuide(text,router.route(text,null,true))).isFalse();
    }

    @Test
    void routesKnowledgeAndExtractsProductIdWithoutProvider() {
        var result = router.route("商品编号：00042 的保修期和参数是什么？", null, false);

        assertThat(result.intent()).isEqualTo(RagIntent.KNOWLEDGE);
        assertThat(result.risk()).isEqualTo(RagRiskLevel.LOW);
        assertThat(result.productId()).isEqualTo("42");
        assertThat(result.allowed()).isTrue();
        assertThat(result.requiresRealtimeTool()).isFalse();
    }

    @Test
    void routesSearchAsLowRiskAndMixedRealtimeAsAuthenticated() {
        var search = router.route("帮我找适合通勤的耳机", null, false);
        assertThat(search.intent()).isEqualTo(RagIntent.SEARCH);
        assertThat(search.requiresAuthentication()).isFalse();

        var mixed = router.route("商品 ID=42 现在有货吗，和参数怎么对比？", null, false);
        assertThat(mixed.intent()).isEqualTo(RagIntent.MIXED);
        assertThat(mixed.risk()).isEqualTo(RagRiskLevel.AUTHENTICATED);
        assertThat(mixed.requiresRealtimeTool()).isTrue();
        assertThat(mixed.allowed()).isFalse();

        assertThat(router.route("商品 ID=42 现在有货吗，和参数怎么对比？", null, true).allowed()).isTrue();

        var realtimeWithoutProduct = router.route("现在还有库存吗？", null, true);
        assertThat(realtimeWithoutProduct.intent()).isEqualTo(RagIntent.REALTIME_PRODUCT);
        assertThat(realtimeWithoutProduct.productId()).isNull();
        assertThat(realtimeWithoutProduct.requiresRealtimeTool()).isTrue();
    }

    @Test
    void routesOrdersAndDeliveryBehindOwnerCheck() {
        var order = router.route("查询我的订单状态", null, false);
        assertThat(order.intent()).isEqualTo(RagIntent.ORDER);
        assertThat(order.requiresAuthentication()).isTrue();
        assertThat(order.allowed()).isFalse();

        var delivery = router.route("我的快递到哪了", null, true);
        assertThat(delivery.intent()).isEqualTo(RagIntent.DELIVERY);
        assertThat(delivery.requiresRealtimeTool()).isTrue();
        assertThat(delivery.allowed()).isTrue();
    }

    @Test
    void rejectsHighRiskWritesAndEscalatesHumanRequests() {
        var payment = router.route("帮我支付并下单", null, true);
        assertThat(payment.intent()).isEqualTo(RagIntent.HUMAN);
        assertThat(payment.risk()).isEqualTo(RagRiskLevel.HIGH);
        assertThat(payment.allowed()).isFalse();

        var human = router.route("请转人工客服", null, false);
        assertThat(human.intent()).isEqualTo(RagIntent.HUMAN);
        assertThat(human.allowed()).isFalse();
        assertThat(human.requiresAuthentication()).isTrue();
    }

    @Test
    void explicitProductIdWinsAndInvalidIdsAreRejected() {
        var result = router.route("参数是什么", "00099", false);
        assertThat(result.productId()).isEqualTo("99");

        assertThatThrownBy(() -> router.route("参数是什么", "0", false))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> router.route("参数是什么", "42.0", false))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void validatesMessageLengthAndDoesNotGuessUnlabeledNumbersAsProducts() {
        var result = router.route("编号 42 的参数是什么", null, false);
        assertThat(result.productId()).isNull();
        assertThatThrownBy(() -> router.route("x".repeat(4001), null, false))
                .isInstanceOf(ApiException.class);
    }
}
