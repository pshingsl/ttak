package com.ttak.settlement.domain;

import java.util.List;

/**
 * 정산 정합성 점검 결과 (requirements.md NFR-INT-02 ~ 04). 정산 기간 하나에 대해 틀린 것의 ID만 담는다 (금액·계좌 값은 담지 않음).
 *  - amountMismatchSettlementIds : 정산 합계가 들어간 항목 합과 다름 (NFR-INT-04)
 *  - itemMissingOrderItemIds     : 구매 확정된 주문 상품인데 판매 정산 항목이 없음 (NFR-INT-02)
 *  - payoutMismatchSettlementIds : 확정 정산인데 지급이 없거나 금액·지급일이 다름, 또는 확정 전 정산에 지급이 있음 (NFR-INT-03)
 * 하나라도 있으면 배치를 FAILED로 끝낸다 (11-4 결정: 돈이 틀리면 멈춘다)
 */
public record SettlementConsistencyReport(List<Long> amountMismatchSettlementIds,
                                          List<Long> itemMissingOrderItemIds,
                                          List<Long> payoutMismatchSettlementIds) {

    public SettlementConsistencyReport {
        amountMismatchSettlementIds = List.copyOf(amountMismatchSettlementIds);
        itemMissingOrderItemIds = List.copyOf(itemMissingOrderItemIds);
        payoutMismatchSettlementIds = List.copyOf(payoutMismatchSettlementIds);
    }

    public boolean isClean() {
        return amountMismatchSettlementIds.isEmpty() && itemMissingOrderItemIds.isEmpty()
                && payoutMismatchSettlementIds.isEmpty();
    }

    /** 로그용 한 줄. ID만 들어 있어 로그에 남겨도 된다 (conventions.md 10장) */
    public String describe() {
        return "금액 불일치 정산 " + amountMismatchSettlementIds
                + ", 정산 항목 없는 확정 주문 상품 " + itemMissingOrderItemIds
                + ", 지급 불일치 정산 " + payoutMismatchSettlementIds;
    }
}