package com.ttak.product.dto;

/**
 * 공개 상품 DB 한 줄 (ProductMapper.xml publicProductRowMap). 목록과 상세가 같이 쓴다.
 * 필드 순서를 바꾸면 XML의 <constructor> arg 순서도 같이 바꿔야 한다.
 *
 * @param storageKey 대표 이미지 경로. 서비스가 주소(/images/...)로 바꾼다
 * @param sellerName 판매자 상호 (seller.business_name)
 */
public record PublicProductRow(
        long productId,
        String name,
        long categoryId,
        String categoryName,
        long price,
        long shippingFee,
        String storageKey,
        String sellerName
) {
}