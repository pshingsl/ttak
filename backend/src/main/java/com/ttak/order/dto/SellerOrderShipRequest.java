package com.ttak.order.dto;

import com.ttak.order.domain.Courier;
import com.ttak.order.domain.SellerOrder;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 발송 요청 (api.md 4.9): { "courier": "CJ", "trackingNo": "123456789012" }
 *
 * [courier를 Enum이 아니라 문자열 + @Pattern으로 받는 이유] (ProductStatusRequest와 같은 방식)
 * Enum으로 받으면 없는 값("DHL")이 JSON 변환 실패가 되어 400은 나지만 fields에 어느 칸인지 안 나온다.
 * @Pattern이면 courier 칸에 이유가 나온다. 검사를 통과한 값만 courierCode()로 Enum으로 바꾼다.
 *
 * [송장번호 정리] "1234-5678-9012"처럼 적어도 받게 하이픈·공백을 지운다 (전화번호와 같은 방식)
 */
public record SellerOrderShipRequest(

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = Courier.CODE_REGEX, message = "CJ, HANJIN, LOTTE, EPOST, LOGEN 중 하나여야 합니다")
        String courier,

        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = SellerOrder.TRACKING_NO_REGEX, message = "숫자 10~14자리여야 합니다")
        String trackingNo
) {

    public SellerOrderShipRequest {
        trackingNo = trackingNo == null ? null : trackingNo.replaceAll("[\\s-]", "");
    }

    /** 검사(@Valid)를 통과한 뒤에만 부른다 */
    public Courier courierCode() {
        return Courier.valueOf(courier);
    }
}