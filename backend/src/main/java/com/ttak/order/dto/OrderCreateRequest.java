package com.ttak.order.dto;

import com.ttak.order.domain.OrderSheet;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 주문 생성 요청 (api.md 4.7): 장바구니에서 고른 줄 + 배송지.
 *
 * List<@NotNull @Positive Long>: 목록 "안의 값"마다 검사한다. [1, null, -3]이면 cartItemIds[1], cartItemIds[2]가 fields로 나간다.
 * @Valid shippingAddress: 안쪽 객체의 검사를 실행한다. 없으면 우편번호가 "abc"여도 통과한다.
 * 중복(같은 ID 두 번)은 어노테이션으로 못 봐서 서비스가 400으로 막는다.
 */
public record OrderCreateRequest(

        @NotNull(message = "필수 값입니다")
        @Size(min = 1, max = OrderSheet.MAX_LINES, message = "1~50개여야 합니다")
        List<@NotNull(message = "필수 값입니다") @Positive(message = "올바른 항목이 아닙니다") Long> cartItemIds,

        @NotNull(message = "필수 값입니다")
        @Valid
        ShippingAddressRequest shippingAddress
) {
}