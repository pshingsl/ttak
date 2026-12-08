package com.ttak.product.domain;

/** 상품 상태 (ERD product.status, ck_product_status) */
public enum ProductStatus {
    ON_SALE,   // 판매 중. 목록과 상세에 보인다
    STOPPED,   // 판매 중지. 판매자만 본다 (8-4)
    DELETED    // 삭제. 아무 데도 안 보이지만 주문 내역에는 남는다 (FR-PRD-05)
}