package com.ttak.product.dto;

/**
 * 주문용 상품 DB 한 줄 (ProductMapper.xml productForOrderRowMap).
 * 서비스가 ProductForOrder(도메인)로 바꾼다: 금액은 Money로, 상태는 Enum으로, 이미지 경로는 주소로.
 * 필드 순서를 바꾸면 XML의 <constructor> arg 순서도 같이 바꿔야 한다.
 */
public record ProductForOrderRow(
        long productId,
        long sellerId,
        long sellerMemberId,
        String sellerName,
        String sellerStatus,
        long categoryId,
        String name,
        long price,
        long shippingFee,
        String status,
        String storageKey
) {
}