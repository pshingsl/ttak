package com.ttak.order.dto;

import com.ttak.order.domain.CartItem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 장바구니 담기 요청 (api.md 4.6-3): { "productId": 101, "quantity": 2 }
 * Long·Integer인 이유: 빠뜨리면 0이 아니라 null이 되어 @NotNull이 막는다 (ProductCreateRequest와 같음)
 */
public record CartItemAddRequest(

        @NotNull(message = "필수 값입니다")
        @Positive(message = "올바른 상품이 아닙니다")
        Long productId,

        @NotNull(message = "필수 값입니다")
        @Min(value = CartItem.MIN_QUANTITY, message = "1개 이상이어야 합니다")
        @Max(value = CartItem.MAX_QUANTITY, message = "99개 이하여야 합니다")
        Integer quantity
) {
}