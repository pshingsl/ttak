package com.ttak.order.dto;

import java.util.List;

/**
 * 판매자 한 명의 장바구니 묶음.
 * @param itemAmount  주문할 수 있는 상품의 금액 합
 * @param shippingFee 주문할 수 있는 상품의 배송비 중 가장 큰 값 (POL-07). 주문할 수 있는 상품이 없으면 0
 */
public record CartSellerGroupResponse(
        long sellerId,
        String sellerName,
        List<CartLineResponse> items,
        long itemAmount,
        long shippingFee
) {
}