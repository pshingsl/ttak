package com.ttak.settlement.domain;

import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 정산 예정 잔액과 미수금 (POL-22): 정산 대기 항목 합계 하나에서 계산 */
class SettlementBalanceTest {

    @Test
    @DisplayName("[POL-22] 합계가 양수면 잔액 = 합계, 미수금 0")
    void positive() {
        SettlementBalance balance = SettlementBalance.fromPayableTotal(Money.of(125_000));

        assertThat(balance.pending()).isEqualTo(Money.of(125_000));
        assertThat(balance.outstanding()).isEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("[POL-22] 합계가 음수면 잔액 0, 미수금 = 절댓값 (환불 차감이 판매보다 큰 경우, P2)")
    void negative() {
        SettlementBalance balance = SettlementBalance.fromPayableTotal(Money.of(-7_000));

        assertThat(balance.pending()).isEqualTo(Money.ZERO);
        assertThat(balance.outstanding()).isEqualTo(Money.of(7_000));
    }

    @Test
    @DisplayName("[POL-22] 합계 0이면 둘 다 0")
    void zero() {
        SettlementBalance balance = SettlementBalance.fromPayableTotal(Money.ZERO);

        assertThat(balance.pending()).isEqualTo(Money.ZERO);
        assertThat(balance.outstanding()).isEqualTo(Money.ZERO);
    }
}