package com.ttak.order.dto;

import java.time.LocalDateTime;

/** 구매 확정 응답 (api.md 4.11): { "orderItemId": 900, "status": "CONFIRMED", "confirmedAt": "..." } */
public record OrderItemConfirmResponse(long orderItemId, String status, LocalDateTime confirmedAt) {
}