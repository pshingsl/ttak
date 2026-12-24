package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 내 주문 목록 한 줄 (api.md 4.8-1).
 * @param status           결제 상태 (APPROVED 등)
 * @param progress         진행 상태: 가장 뒤처진 판매자 주문 기준 (OrderProgress 이름. PREPARING, SHIPPING, DELIVERED, CONFIRMED, CANCELED)
 * @param confirmableCount 지금 구매 확정할 수 있는 주문 상품 수 (배송 완료 + ORDERED). 목록에서 "확정할 상품 N개" 안내용
 */
public record OrderSummaryResponse(long paymentId, String orderNo, String orderName, String status,
                                   long totalAmount, LocalDateTime orderedAt, LocalDateTime approvedAt,
                                   String progress, int confirmableCount) {
}