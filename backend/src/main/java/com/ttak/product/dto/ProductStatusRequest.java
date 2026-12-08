package com.ttak.product.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 판매 중지·재개 요청 (FR-PRD-02): { "status": "STOPPED" } 또는 { "status": "ON_SALE" }
 *
 * Enum(ProductStatus) 대신 문자열 + @Pattern인 이유:
 * Enum으로 받으면 "DELETED"도 들어올 수 있다. 삭제는 DELETE API로만 하게, 두 값만 받는다.
 * 없는 값("SOLD")은 Enum 변환 실패로 400이 나지만, fields에 이유가 안 나온다. @Pattern이면 status 칸에 이유가 나온다.
 */
public record ProductStatusRequest(
        @NotNull(message = "필수 값입니다")
        @Pattern(regexp = "ON_SALE|STOPPED", message = "ON_SALE 또는 STOPPED만 가능합니다")
        String status
) {
}