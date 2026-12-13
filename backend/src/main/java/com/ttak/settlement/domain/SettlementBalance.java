package com.ttak.settlement.domain;

import com.ttak.common.money.Money;

/**
 * 판매자의 정산 대기 잔액과 미수금 (POL-22). 둘 다 저장하지 않고 "정산 대기 항목 합계" 하나에서 계산한다.
 *  - 합계가 0 이상: 정산 예정 잔액 = 합계, 미수금 = 0
 *  - 합계가 음수  : 정산 예정 잔액 = 0,   미수금 = 합계의 절댓값
 * 판매자 화면(11-3), 관리자 판매자 목록(P2), 2차 확정의 보류 판단(P2)이 모두 이 계산을 쓴다 (POL-22 "계산은 한곳에")
 */
public record SettlementBalance(Money pending, Money outstanding) {

    public static SettlementBalance fromPayableTotal(Money payableTotal) {
        if (payableTotal.isNegative()) {
            return new SettlementBalance(Money.ZERO, payableTotal.negate());
        }
        return new SettlementBalance(payableTotal, Money.ZERO);
    }
}