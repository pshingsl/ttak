package com.ttak.settlement.domain;

/** 정산 항목 종류 (ERD settlement_item.item_type, ck_settlement_item_type). #10에서는 SALE, SHIPPING_FEE만 만든다 */
public enum SettlementItemType {
    SALE,                  // 주문 상품 판매 (구매 확정 때, POL-04)
    SHIPPING_FEE,          // 판매자별 주문의 배송비 (첫 구매 확정 때, POL-07)
    REFUND_DEDUCTION,      // P2 관리자 환불 차감
    SHIPPING_FEE_REFUND,   // P2
    ADJUSTMENT,            // P2 조정
    CARRY_OVER             // #11 이월
}