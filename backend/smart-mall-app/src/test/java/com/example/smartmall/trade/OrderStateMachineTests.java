// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 OrderStateMachine，用于集中定义订单允许的状态迁移及终态边界，供支付履约售后流程校验。
import com.example.smartmall.trade.domain.OrderStateMachine;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;

// 验证 OrderStateMachine 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderStateMachineTests {

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证状态机允许已定义的订单迁移。
    void acceptsDocumentedOrderTransitions() {
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从等待用户支付到支付成功等待仓库处理允许流转。
                OrderStatus.PENDING_PAYMENT, OrderStatus.PAID)).isTrue();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从等待用户支付到订单或支付已取消允许流转。
                OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED)).isTrue();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从支付成功等待仓库处理到仓库已认领并正在拣货允许流转。
                OrderStatus.PAID, OrderStatus.PICKING)).isTrue();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从支付成功等待仓库处理到商品已交付承运商允许流转。
                OrderStatus.PAID, OrderStatus.SHIPPED)).isTrue();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从商品已交付承运商到业务处理已完成允许流转。
                OrderStatus.SHIPPED, OrderStatus.COMPLETED)).isTrue();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从订单正在售后处理到订单或支付已取消允许流转。
                OrderStatus.AFTER_SALE, OrderStatus.CANCELLED)).isTrue();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证状态机拒绝非法迁移和终态继续流转。
    void rejectsIllegalAndTerminalTransitions() {
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从等待用户支付到商品已交付承运商不允许流转。
                OrderStatus.PENDING_PAYMENT, OrderStatus.SHIPPED)).isFalse();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition(
                // 验证从业务处理已完成到支付成功等待仓库处理不允许流转。
                OrderStatus.COMPLETED, OrderStatus.PAID)).isFalse();
        // 断言判断订单当前状态是否允许流转到目标状态所得结果符合本场景期望。
        assertThat(OrderStateMachine.canTransition("PENDING_PAYMENT", "UNKNOWN")).isFalse();
        // 断言取得指定订单状态允许到达的后续状态集合所得结果符合本场景期望。
        assertThat(OrderStateMachine.allowedNext(OrderStatus.CANCELLED)).isEqualTo(Set.of());
    }
}
