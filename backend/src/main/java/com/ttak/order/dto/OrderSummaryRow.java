package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 내 주문 목록 DB 한 줄 (PaymentMapper.xml orderSummaryRowMap). 필드 순서 = XML <constructor> arg 순서.
 *
 * @param firstProductName 첫 주문 상품 이름 (order_item_id가 가장 작은 것 = 요청의 첫 줄, 9-3 저장 순서)
 * @param itemCount        주문 상품 줄 수
 * @param paidCount        발송 전(PAID) 판매자 주문 수        ┐
 * @param shippedCount     배송 중(SHIPPED) 판매자 주문 수      │ 진행 상태(OrderProgress)를 정하는 데 쓴다
 * @param deliveredCount   배송 완료(DELIVERED) 판매자 주문 수  │ (FR-ORD-08, 2026-12-24 결정)
 * @param confirmableCount 배송 완료된 판매자 주문 안의 ORDERED 주문 상품 수 ┘
 */
public record OrderSummaryRow(long paymentId, String orderNo, long totalAmount, String status,
                              LocalDateTime orderedAt, LocalDateTime approvedAt,
                              String firstProductName, int itemCount,
                              int paidCount, int shippedCount, int deliveredCount, int confirmableCount) {
}