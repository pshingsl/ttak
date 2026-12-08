package com.ttak.product.dto;

import java.time.LocalDateTime;

/** 내 상품 목록의 한 줄 (api.md 4.5-2) */
public record SellerProductResponse(
        long productId,
        String name,
        long categoryId,
        String categoryName,
        long price,
        long shippingFee,
        String status,
        String mainImageUrl,
        LocalDateTime createdAt
) {
}