package com.ttak.product.dto;

/**
 * 이미지 업로드 응답 (api.md 4.5-1).
 * imageId는 상품 등록(4.5)의 mainImageId로 넣는다. imageUrl은 등록 화면의 미리보기용.
 */
public record ProductImageUploadResponse(long imageId, String imageUrl) {
}