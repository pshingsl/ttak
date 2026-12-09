package com.ttak.order.dto;

import java.time.LocalDateTime;

/** 주문 상세의 판매자별 주문 한 줄 (SellerOrderMapper.xml sellerOrderRowMap). sellerName은 지금 상호 */
public record SellerOrderRow(long sellerOrderId, String sellerName, String status, long itemAmount, long shippingFee,
                             String courier, String trackingNo, LocalDateTime shippedAt, LocalDateTime deliveredAt) {
}