package com.example.smartmall.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.trade.domain.OrderStateMachine;
import com.example.smartmall.trade.domain.OrderStatus;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OrderStateMachineTests {

    @Test
    void acceptsDocumentedOrderTransitions() {
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.PENDING_PAYMENT, OrderStatus.PAID)).isTrue();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.PAID, OrderStatus.PICKING)).isTrue();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.PAID, OrderStatus.SHIPPED)).isTrue();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.SHIPPED, OrderStatus.COMPLETED)).isTrue();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.AFTER_SALE, OrderStatus.CANCELLED)).isTrue();
    }

    @Test
    void rejectsIllegalAndTerminalTransitions() {
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.PENDING_PAYMENT, OrderStatus.SHIPPED)).isFalse();
        assertThat(OrderStateMachine.canTransition(
                OrderStatus.COMPLETED, OrderStatus.PAID)).isFalse();
        assertThat(OrderStateMachine.canTransition("PENDING_PAYMENT", "UNKNOWN")).isFalse();
        assertThat(OrderStateMachine.allowedNext(OrderStatus.CANCELLED)).isEqualTo(Set.of());
    }
}
