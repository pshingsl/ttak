package com.ttak.demo.domain;

import java.util.List;

/**
 * 데모 데이터의 "처음 상태" (FR-AUTH-07, S-10, #13 결정: 앱이 만들고 매일 되돌림).
 * README에 공개하는 가짜 데이터다 (conventions.md 9장 예외: 처음부터 공개용으로 만든 가짜 계정).
 * 사업자번호·계좌번호도 형식만 맞춘 가짜 값이다.
 *
 * 도메인 객체라 Spring을 모른다 (conventions.md 1장).
 */
public final class DemoCatalog {

    public static final String BUYER_NICKNAME = "데모구매자";
    public static final String SELLER_NICKNAME = "데모판매자";

    public static final String BUSINESS_NUMBER = "9990000001";   // 가짜 (형식만 맞춤, POL-26)
    public static final String BUSINESS_NAME = "딱 데모상점";

    public static final String BANK_CODE = "004";
    /** 가짜 계좌번호. 끝자리 123 → 모의 은행에서 송금 성공 (api.md 3.10) */
    public static final String ACCOUNT_NUMBER = "11000000000123";
    public static final String ACCOUNT_HOLDER = "데모판매자";

    /** 기본 상품 수. 설정 protected-product-ids의 개수와 같아야 한다 */
    public static final int BASE_PRODUCT_COUNT = 3;

    private DemoCatalog() {
    }

    /**
     * 기본 상품 세 개. 상품 ID는 설정(protected-product-ids)에서 받는다: 실제 서버는 1, 2, 3이고
     * 테스트는 다른 테스트의 상품과 겹치지 않게 큰 번호를 쓴다.
     */
    public static List<DemoBaseProduct> baseProducts(List<Long> productIds) {
        if (productIds.size() != BASE_PRODUCT_COUNT) {
            throw new IllegalArgumentException("데모 기본 상품 ID는 " + BASE_PRODUCT_COUNT + "개여야 합니다");
        }
        return List.of(
                new DemoBaseProduct(productIds.get(0), 1, "데모 기본 반팔 티셔츠", 19_900, 3_000,
                        "products/2026/01/00000000-0000-0000-0000-00000000d001.png", 0x4A7BD0),
                new DemoBaseProduct(productIds.get(1), 2, "데모 제주 감귤 3kg", 15_000, 0,
                        "products/2026/01/00000000-0000-0000-0000-00000000d002.png", 0xF29A2E),
                new DemoBaseProduct(productIds.get(2), 3, "데모 머그컵", 9_800, 2_500,
                        "products/2026/01/00000000-0000-0000-0000-00000000d003.png", 0x5BAA6A));
    }
}