package com.ttak.order.domain;

/** 구매 확정 방식 (ERD order_item.confirm_type, ck_order_item_confirm_type) */
public enum ConfirmType {
    MANUAL,   // 구매자가 직접 (T-21)
    AUTO      // 자동 구매 확정 배치 (T-22, 10-5)
}