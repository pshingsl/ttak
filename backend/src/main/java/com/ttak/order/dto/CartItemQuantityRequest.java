package com.ttak.order.dto;

import com.ttak.order.domain.CartItem;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 수량 변경 요청 (api.md 4.6-3): { "quantity": 5 }. 더하기가 아니라 "이 수량으로" 바꾼다 */
public record CartItemQuantityRequest(

        @NotNull(message = "필수 값입니다")
        @Min(value = CartItem.MIN_QUANTITY, message = "1개 이상이어야 합니다")
        @Max(value = CartItem.MAX_QUANTITY, message = "99개 이하여야 합니다")
        Integer quantity
) {
}