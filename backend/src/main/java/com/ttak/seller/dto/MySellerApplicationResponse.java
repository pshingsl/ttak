package com.ttak.seller.dto;

/**
 * 내 판매자 신청 상태 (GET /api/seller-applications/me, api.md 4.3-1).
 * 반려됐으면 rejectReason을 보여주고, 화면은 이 값들로 재신청 양식을 미리 채운다.
 * 사업자번호는 본인 정보라 원문을 돌려준다. 계좌번호는 가린 값만 (POL-37).
 *
 * @param rejectReason 반려 사유. 반려(REJECTED)일 때만 있고, 나머지는 null
 */
public record MySellerApplicationResponse(
        long sellerId,
        String status,
        String businessNumber,
        String businessName,
        String bankCode,
        String accountNumberMasked,
        String accountHolder,
        String rejectReason
) {
}