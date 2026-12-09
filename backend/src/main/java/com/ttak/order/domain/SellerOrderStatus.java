package com.ttak.order.domain;

/** 판매자별 주문 상태 (ERD seller_order.status, state-machines.md 2장). 전이 규칙은 9-5에서 추가 */
public enum SellerOrderStatus {
    PAYMENT_PENDING,  // 결제 전 (주문서 생성)
    PAID,             // 결제 완료. 판매자가 발송할 차례
    SHIPPED,
    DELIVERED,
    CANCELED          // 결제 실패
}