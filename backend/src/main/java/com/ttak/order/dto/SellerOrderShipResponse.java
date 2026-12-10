package com.ttak.order.dto;

/** 발송 응답 (api.md 4.9): { "sellerOrderId": 700, "status": "SHIPPED" } */
public record SellerOrderShipResponse(long sellerOrderId, String status) {
}