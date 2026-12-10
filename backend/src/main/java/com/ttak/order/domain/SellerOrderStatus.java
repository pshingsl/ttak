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


    /**
     * 판매자 주문 목록(api.md 4.9-1)의 status 조건으로 받을 수 있는 값.
     * 결제 전(PAYMENT_PENDING)은 판매자가 할 일이 없는 "결제 시도"라 보여주지 않는다 (10-1).
     *
     * [주의] 목록에서 실제로 거르는 기준은 이 메서드가 아니라 "결제된 주문만"(PaymentStatus.isVisibleToBuyer)이다.
     * 상태만으로는 결제 실패로 취소된 주문(T-12)과 결제 후 환불로 취소된 주문(T-15, P2)을 구별할 수 없기 때문이다.
     */
    public boolean isListableBySeller() {
        return this != PAYMENT_PENDING;
    }

    /**
     * 판매자에게 구매자의 배송지(받는 사람, 연락처, 주소)를 보여주는 상태 (10-1 결정).
     * 발송하는 데 필요한 동안(결제 완료, 발송)만 보여주고, 배송 완료·취소 뒤에는 숨긴다 (개인정보 최소화).
     */
    public boolean revealsShippingAddress() {
        return this == PAID || this == SHIPPED;
    }
}