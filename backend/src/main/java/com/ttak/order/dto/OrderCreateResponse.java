package com.ttak.order.dto;

import java.util.List;

/**
 * 주문 생성 결과 (api.md 4.7). 프론트는 orderNo, totalAmount, orderName으로 Toss 결제창을 연다.
 * totalAmount는 서버가 지금 가격으로 계산한 값이다. 장바구니에서 본 금액과 다를 수 있어서 화면이 이 값을 다시 보여준다 (9-2 약점 3)
 */
public record OrderCreateResponse(
        long paymentId,
        String orderNo,
        long totalAmount,
        String orderName,
        List<SellerOrderSummary> sellerOrders
) {

    public record SellerOrderSummary(String sellerName, long itemAmount, long shippingFee) {
    }
}