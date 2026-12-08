package com.ttak.product.dto;

/**
 * 공개 상품 (api.md 4.6 목록의 한 줄, 4.6-1 상세).
 * 판매자는 상호만 보여준다. 판매자 ID, 사업자번호, 계좌는 넣지 않는다.
 */
public record PublicProductResponse(
        long productId,
        String name,
        long categoryId,
        String categoryName,
        long price,
        long shippingFee,
        String mainImageUrl,
        String sellerName
) {
}