package com.ttak.product.dto;

import java.time.LocalDateTime;

/**
 * 내 상품 목록의 DB 한 줄 (ProductMapper.xml sellerProductRowMap이 만든다).
 * 화면용 응답(SellerProductResponse)과 나눈 이유: DB에는 이미지 "경로"(storageKey)가 있고,
 * 화면에는 "주소"(/images/...)가 나가야 한다. 주소는 설정(ImageProperties)으로 만들어서 서비스가 바꾼다.
 * 필드 순서를 바꾸면 XML의 <constructor> arg 순서도 같이 바꿔야 한다.
 *
 * @param storageKey 대표 이미지 경로. 없으면 null
 */
public record SellerProductRow(
        long productId,
        String name,
        long categoryId,
        String categoryName,
        long price,
        long shippingFee,
        String status,
        String storageKey,
        LocalDateTime createdAt
) {
}