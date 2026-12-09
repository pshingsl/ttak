package com.ttak.order.dto;

import com.ttak.order.domain.OrderNo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 결제 승인 요청 (api.md 4.8). 프론트가 Toss 결제창 성공 주소에서 받은 세 값을 그대로 보낸다.
 * paymentKey 길이는 DB 컬럼(200)과 같게 (conventions.md 9장).
 * toString에서 paymentKey를 가린다 (conventions.md 10장).
 */
public record PaymentConfirmRequest(

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = OrderNo.TOSS_RULE, message = "올바른 주문번호가 아닙니다")
        String orderNo,

        @NotBlank(message = "필수 값입니다")
        @Size(max = 200, message = "200자 이하여야 합니다")
        String paymentKey,

        @NotNull(message = "필수 값입니다")
        @Positive(message = "0보다 커야 합니다")
        Long amount
) {

    @Override
    public String toString() {
        return "PaymentConfirmRequest[orderNo=" + orderNo + ", amount=" + amount + "]";
    }
}