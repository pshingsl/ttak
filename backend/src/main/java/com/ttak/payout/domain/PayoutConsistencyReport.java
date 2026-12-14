package com.ttak.payout.domain;

import java.util.List;

/**
 * 지급 정합성 점검 결과 (NFR-INT-03). 하루 동안 지급 완료·성공한 것에 대해 틀린 지급의 ID만 담는다.
 *  - paidWithoutOneSuccess : 지급 완료(PAID)인데 성공한 시도가 정확히 하나가 아님 (0개면 송금 근거 없음)
 *  - successNotPaid        : 성공한 시도가 있는데 지급이 PAID가 아님 (돈은 나갔는데 완료 처리 안 됨)
 *  - settlementNotPaid     : 지급은 PAID인데 정산이 PAID가 아님 (T-53과 T-44가 갈라짐)
 */
public record PayoutConsistencyReport(List<Long> paidWithoutOneSuccess, List<Long> successNotPaid,
                                      List<Long> settlementNotPaid) {

    public PayoutConsistencyReport {
        paidWithoutOneSuccess = List.copyOf(paidWithoutOneSuccess);
        successNotPaid = List.copyOf(successNotPaid);
        settlementNotPaid = List.copyOf(settlementNotPaid);
    }

    public boolean isClean() {
        return paidWithoutOneSuccess.isEmpty() && successNotPaid.isEmpty() && settlementNotPaid.isEmpty();
    }

    /** 로그용 한 줄. 지급 ID만 (conventions.md 10장) */
    public String describe() {
        return "성공 시도가 하나가 아닌 완료 지급 " + paidWithoutOneSuccess
                + ", 성공했는데 완료 아닌 지급 " + successNotPaid
                + ", 정산이 완료 아닌 완료 지급 " + settlementNotPaid;
    }
}