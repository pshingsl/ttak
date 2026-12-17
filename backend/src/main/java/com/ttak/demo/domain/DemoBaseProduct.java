package com.ttak.demo.domain;

/**
 * 데모 기본 상품 하나 (FR-AUTH-07, S-10). 매일 초기화하면 이 값으로 되돌아간다.
 *
 * @param productId  고정 상품 ID (설정 ttak.demo.protected-product-ids와 같음 → 삭제·판매 중지 불가)
 * @param categoryId V5 기준 데이터 (1 의류, 2 식품, 3 기타)
 * @param imageKey   대표 이미지 저장 경로. 이미지 주소 규칙(products/연/월/UUID.png, ImageFileController)에 맞춘 고정값
 * @param rgb        대표 이미지 색 (앱이 그림을 만들어 저장한다. 저장소에 이미지 파일을 두지 않음)
 */
public record DemoBaseProduct(long productId, long categoryId, String name, long price, long shippingFee,
                              String imageKey, int rgb) {
}