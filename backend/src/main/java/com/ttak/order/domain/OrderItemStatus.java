package com.ttak.order.domain;

/** 주문 상품 상태 (ERD order_item.status, state-machines.md 3장). 전이 규칙은 구매 확정(#11)에서 추가 */
public enum OrderItemStatus {
    ORDERED,
    CONFIRMED,
    REFUND_REQUESTED,  // P2
    REFUNDED           // P2
}