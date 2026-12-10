package com.ttak.common.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 수수료 부가세 (POL-06, 10-4 결정: 원 미만 버림) */
class FeeVatRateTest {

    @Test
    @DisplayName("[POL-06] 0%면 부가세는 항상 0원")
    void zeroPercent() {
        assertThat(new FeeVatRate(0).vatOf(Money.of(1_199))).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("[10-4 결정] 10%: 수수료 1,199원 → 119.9 → 119원 (버림), 1,200원 → 120원")
    void tenPercentFloors() {
        FeeVatRate tenPercent = new FeeVatRate(1_000);

        assertThat(tenPercent.vatOf(Money.of(1_199))).isEqualTo(Money.of(119));
        assertThat(tenPercent.vatOf(Money.of(1_200))).isEqualTo(Money.of(120));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 10_001})
    @DisplayName("부가세율은 0% ~ 100%만 (설정 실수를 바로 알린다)")
    void range(int basisPoints) {
        assertThatThrownBy(() -> new FeeVatRate(basisPoints)).isInstanceOf(IllegalArgumentException.class);
    }
}