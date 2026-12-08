package com.ttak.seller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 반려 요청 (api.md 4.4, FR-SEL-03: 사유 필수).
 * 사유는 신청자 화면에 그대로 보인다. 앞뒤 공백은 지운다.
 */
public record SellerRejectRequest(
        @NotBlank(message = "반려 사유는 필수입니다")
        @Size(max = 500, message = "500자 이하여야 합니다")
        String reason
) {
    public SellerRejectRequest {
        reason = reason == null ? null : reason.strip();
    }
}