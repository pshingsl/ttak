package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CartItemTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 10, 0);

    @ParameterizedTest(name = "수량 {0}")
    @ValueSource(ints = {1, 99})
    @DisplayName("[E-01] 수량 1과 99는 만들 수 있다")
    void boundaries(int quantity) {
        assertThat(CartItem.create(1L, 2L, quantity, NOW).getQuantity()).isEqualTo(quantity);
    }

    @ParameterizedTest(name = "수량 {0}")
    @ValueSource(ints = {0, 100})
    @DisplayName("[E-01] 수량 0, 100은 예외 (요청 검증이 먼저 막으므로 여기 오면 코드 실수)")
    void outOfRange(int quantity) {
        assertThatThrownBy(() -> CartItem.create(1L, 2L, quantity, NOW)).isInstanceOf(IllegalArgumentException.class);
    }
}