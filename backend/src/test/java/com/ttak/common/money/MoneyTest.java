package com.ttak.common.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class MoneyTest {

    @Test
    @DisplayName("[POL-02] 더하기와 빼기는 새 금액을 돌려주고 원래 금액은 바뀌지 않는다")
    void plusAndMinusReturnNewMoney() {
        Money original = Money.of(10_000);

        Money added = original.plus(Money.of(3_000));
        Money subtracted = original.minus(Money.of(15_000));

        assertThat(added).isEqualTo(Money.of(13_000));
        assertThat(subtracted).isEqualTo(Money.of(-5_000));
        assertThat(original).isEqualTo(Money.of(10_000));
    }

    @Test
    @DisplayName("[POL-02] 단가에 수량을 곱한다")
    void times() {
        assertThat(Money.of(12_500).times(3)).isEqualTo(Money.of(37_500));
    }

    @Test
    @DisplayName("[POL-02] 부호를 바꿔 환불 차감 금액을 만든다")
    void negate() {
        assertThat(Money.of(10_000).negate()).isEqualTo(Money.of(-10_000));
    }

    @Test
    @DisplayName("[S-08] long 범위를 넘으면 조용히 틀린 값이 아니라 예외가 난다")
    void overflowThrows() {
        Money max = Money.of(Long.MAX_VALUE);

        assertThatThrownBy(() -> max.plus(Money.of(1)))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> max.times(2))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    @DisplayName("[S-08] 빼기와 부호 바꾸기도 long 범위를 넘으면 예외가 난다")
    void minusAndNegateOverflowThrows() {
        Money min = Money.of(Long.MIN_VALUE);

        assertThatThrownBy(() -> min.minus(Money.of(1)))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(min::negate)
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    @DisplayName("[POL-02] 양수와 음수를 구분한다. 0은 둘 다 아니다")
    void sign() {
        assertThat(Money.of(1).isPositive()).isTrue();
        assertThat(Money.of(-1).isNegative()).isTrue();
        assertThat(Money.ZERO.isPositive()).isFalse();
        assertThat(Money.ZERO.isNegative()).isFalse();
    }

    @Test
    @DisplayName("[POL-07] max는 둘 중 큰 금액, 같으면 그 금액")
    void max() {
        assertThat(Money.of(3_000).max(Money.of(2_500))).isEqualTo(Money.of(3_000));
        assertThat(Money.of(0).max(Money.of(2_500))).isEqualTo(Money.of(2_500));
        assertThat(Money.of(3_000).max(Money.of(3_000))).isEqualTo(Money.of(3_000));
    }
}
