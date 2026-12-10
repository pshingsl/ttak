package com.ttak.order.domain;

/** 배송 완료를 누가 처리했는지 (ERD seller_order.delivered_by_type, E-05). 관리자면 작업 기록에 관리자 ID가 남는다 */
public enum DeliveredByType {
    SELLER,
    ADMIN
}