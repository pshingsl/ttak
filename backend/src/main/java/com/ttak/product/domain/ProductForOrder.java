package com.ttak.product.domain;

import com.ttak.common.money.Money;

/**
 * 장바구니(9-2)와 주문 생성(9-3)이 보는 상품 정보. ProductQueryService.findForOrder가 만든다.
 *
 * [공개 상품 조회와 따로 둔 이유]
 * 공개 조회는 "판매 중 + 승인된 판매자"만 읽는다. 장바구니는 담은 뒤 판매가 중지된 상품도
 * "주문할 수 없음"으로 보여줘야 해서 상태와 관계없이 읽고, 판단은 isOrderable()이 한다.
 * 또 자기 상품 구매 확인(POL-38)에 판매자의 회원 ID가 필요한데, 공개 응답에는 넣으면 안 되는 값이다.
 *
 * [판매자 상태를 boolean으로 받는 이유]
 * product 도메인이 seller 도메인의 Enum을 알지 않게, 필요한 사실("승인됐나")만 받는다.
 *
 * @param sellerMemberId 판매자의 회원 ID. 자기 상품 구매 확인에만 쓴다. 응답에 내보내지 않는다
 * @param mainImageUrl   대표 이미지 주소. 없으면 null
 */
public record ProductForOrder(
        long productId,
        long sellerId,
        long sellerMemberId,
        String sellerName,
        boolean sellerApproved,
        long categoryId,
        String name,
        Money price,
        Money shippingFee,
        ProductStatus status,
        String mainImageUrl
) {

    /**
     * 지금 주문할 수 있나: 판매 중 + 판매자가 승인 상태 (state-machines.md 상품 절, 공개 조회와 같은 조건).
     * 판매자 조건이 없으면 판매 중지된 판매자(P2)의 상품이 ON_SALE 그대로 주문된다 (8-5에서 찾은 문제와 같음)
     */
    public boolean isOrderable() {
        return status == ProductStatus.ON_SALE && sellerApproved;
    }

    /** 이 회원이 판 상품인가 (POL-38 자기 상품 구매 금지) */
    public boolean isSoldBy(long memberId) {
        return sellerMemberId == memberId;
    }
}