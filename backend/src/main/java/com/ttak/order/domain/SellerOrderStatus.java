package com.ttak.order.domain;

/** 판매자별 주문 상태 (ERD seller_order.status, state-machines.md 2장) */
public enum SellerOrderStatus {
    PAYMENT_PENDING,  // 결제 전 (주문서 생성, T-10)
    PAID,             // 결제 완료. 판매자가 발송할 차례 (T-11)
    SHIPPED,          // T-13
    DELIVERED,        // T-14 ■ (P2 환불 제외)
    CANCELED;         // 결제 실패 (T-12) 또는 전체 환불 (T-15, P2) ■

    public boolean canChangeTo(SellerOrderStatus next) {
        return switch (this) {
            case PAYMENT_PENDING -> next == PAID || next == CANCELED;   // T-11, T-12
            case PAID -> next == SHIPPED || next == CANCELED;           // T-13, T-15
            case SHIPPED -> next == DELIVERED || next == CANCELED;      // T-14, T-15
            case DELIVERED -> next == CANCELED;                         // T-15 (P2)
            case CANCELED -> false;
        };
    }
}