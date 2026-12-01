package com.ttak.common.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class FeeRateTest {
    private final FeeRate twelvePercent = FeeRate.ofBasisPoints(1_200);

    @Test
    @DisplayName("[POL-04] 12%면 10,000원의 수수료는 1,200원")
    void feeOf() {
        assertThat(twelvePercent.feeOf(Money.of(10_000))).isEqualTo(Money.of(1_200));
    }

    @Test
    @DisplayName("[POL-04] 원 미만은 버린다: 999원 × 12% = 119.88원 → 119원")
    void truncatesBelowOneWon() {
        assertThat(twelvePercent.feeOf(Money.of(999))).isEqualTo(Money.of(119));
    }

    @Test
    @DisplayName("[POL-04] 아주 작은 금액은 수수료가 0원이 될 수 있다: 99원 × 0.01% = 0.0099원 → 0원")
    void tinyFeeBecomesZero() {
        assertThat(FeeRate.ofBasisPoints(1).feeOf(Money.of(99))).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("[POL-04] 환불 차감(음수 금액)의 수수료는 원래 수수료와 크기가 같다: -999원 → -119원")
    void negativeAmountIsSymmetric() {
        Money originalFee = twelvePercent.feeOf(Money.of(999));
        Money refundFee = twelvePercent.feeOf(Money.of(-999));

        assertThat(refundFee).isEqualTo(originalFee.negate());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 10_001})
    @DisplayName("[POL-03] 0% 이하나 100% 초과는 수수료율로 만들 수 없다")
    void invalidRate(int basisPoints) {
        assertThatThrownBy(() -> FeeRate.ofBasisPoints(basisPoints))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 10_000})
    @DisplayName("[POL-03] 경계 안쪽인 0.01%와 100%는 만들 수 있다")
    void boundaryRateIsValid(int basisPoints) {
        assertThat(FeeRate.ofBasisPoints(basisPoints).basisPoints()).isEqualTo(basisPoints);
    }

    @Test
    @DisplayName("[POL-03] 30% 정책 상한은 FeeRate가 아니라 등록할 때 검사한다: 30.01%도 만들 수 있다")
    void policyLimitIsNotCheckedHere() {
        assertThat(FeeRate.ofBasisPoints(3_001).basisPoints()).isEqualTo(3_001);
    }

    @Test
    @DisplayName("[S-08] 금액 × 요율 곱셈이 long 범위를 넘으면 예외가 난다")
    void overflowThrows() {
        assertThatThrownBy(() -> twelvePercent.feeOf(Money.of(Long.MAX_VALUE)))
                .isInstanceOf(ArithmeticException.class);
    }
}
