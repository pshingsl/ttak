package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 배송 완료 응답 (api.md 4.10). 판매자와 관리자 API가 같이 쓴다.
 * autoConfirmAt: 자동 구매 확정 예정 시각 = 배송 완료 날짜 + 7일 00:00 (POL-09)
 */
public record SellerOrderDeliverResponse(long sellerOrderId, String status, LocalDateTime deliveredAt,
                                         LocalDateTime autoConfirmAt) {
}