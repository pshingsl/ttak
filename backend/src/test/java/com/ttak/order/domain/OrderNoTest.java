package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderNoTest {

    @Test
    @DisplayName("[FR-ORD-05] 주문번호는 ORD-날짜-UUID 32자리이고 Toss orderId 규칙을 지킨다")
    void issue() {
        UUID fixed = UUID.fromString("3f2a9c0b-1d4e-4f5a-8b7c-6d5e4f3a2b1c");

        OrderNo orderNo = OrderNo.issue(LocalDate.of(2026, 12, 10), fixed);

        assertThat(orderNo.value()).isEqualTo("ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c");
        assertThat(orderNo.value()).hasSize(45).matches(OrderNo.TOSS_RULE);
    }

    @Test
    @DisplayName("[Toss 규칙] 규칙에 맞지 않는 값으로는 만들 수 없다")
    void rejectsInvalid() {
        assertThatThrownBy(() -> new OrderNo("ORD1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OrderNo("주문-20261210")).isInstanceOf(IllegalArgumentException.class);
    }
}