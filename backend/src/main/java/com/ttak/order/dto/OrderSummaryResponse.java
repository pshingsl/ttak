package com.ttak.order.dto;

import java.time.LocalDateTime;

/** 내 주문 목록 한 줄 (api.md 4.8-1) */
public record OrderSummaryResponse(long paymentId, String orderNo, String orderName, String status,
                                   long totalAmount, LocalDateTime orderedAt, LocalDateTime approvedAt) {
}