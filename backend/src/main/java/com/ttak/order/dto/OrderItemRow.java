package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 주문 상세의 주문 상품 한 줄 (OrderItemMapper.xml orderItemRowMap).
 * 요율·카테고리는 읽지 않는다: 구매자에게 보여주지 않는 값이다 (9-6 결정)
 */
public record OrderItemRow(long orderItemId, long sellerOrderId, long productId, String productName,
                           long unitPrice, int quantity, long amount, String status,
                           LocalDateTime autoConfirmAt, LocalDateTime confirmedAt) {
}