package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 내 주문 목록 DB 한 줄 (PaymentMapper.xml orderSummaryRowMap). 필드 순서 = XML <constructor> arg 순서.
 * @param firstProductName 첫 주문 상품 이름 (order_item_id가 가장 작은 것 = 요청의 첫 줄, 9-3 저장 순서)
 * @param itemCount        주문 상품 줄 수
 */
public record OrderSummaryRow(long paymentId, String orderNo, long totalAmount, String status,
                              LocalDateTime orderedAt, LocalDateTime approvedAt,
                              String firstProductName, int itemCount) {
}