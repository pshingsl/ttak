package com.ttak.seller.dto;

import java.time.LocalDateTime;

/**
 * 판매자 정보 (GET /api/seller/profile, api.md 4.3-2, FR-SEL-02).
 * 계좌번호는 가린 값만 (POL-37). 원문은 지급할 때만 복호화한다.
 */
public record SellerProfileResponse(
        long sellerId,
        String status,
        String businessNumber,
        String businessName,
        LocalDateTime approvedAt,
        String bankCode,
        String accountNumberMasked,
        String accountHolder
) {
}