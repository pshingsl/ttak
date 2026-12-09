package com.ttak.order.dto;

import com.ttak.order.domain.CartItem;

/** 담기·수량 변경 결과: 그 줄의 지금 수량 */
public record CartItemResponse(long cartItemId, long productId, int quantity) {

    public static CartItemResponse from(CartItem item) {
        return new CartItemResponse(item.getCartItemId(), item.getProductId(), item.getQuantity());
    }
}