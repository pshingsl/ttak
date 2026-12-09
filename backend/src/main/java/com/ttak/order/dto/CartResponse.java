package com.ttak.order.dto;

import java.util.List;

/**
 * 내 장바구니 (api.md 4.6-3). 판매자별로 묶는다 (UI-B-04).
 *
 * @param totalAmount 주문할 수 있는 상품만의 (상품 금액 + 배송비) 합. 화면 안내용이다:
 *                    실제 결제 금액은 주문 생성(9-3)이 고른 항목으로 다시 계산한다
 */
public record CartResponse(List<CartSellerGroupResponse> sellerGroups, long totalAmount) {

    public static CartResponse empty() {
        return new CartResponse(List.of(), 0L);
    }
}