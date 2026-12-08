package com.ttak.seller.dto;

import java.time.LocalDateTime;

/**
 * 관리자 신청 목록의 한 줄 (api.md 4.4-1). 매퍼가 바로 이 record를 만든다 (SellerMapper.xml applicationItemMap).
 * 필드 순서를 바꾸면 XML의 <constructor> arg 순서도 같이 바꿔야 한다.
 * 계좌번호는 가린 값만 (POL-37). 관리자도 원문을 보지 않는다.
 *
 * @param appliedAt 신청(재신청 포함) 시각. seller.updated_at
 */
public record AdminSellerApplicationItem(
        long sellerId,
        long memberId,
        String status,
        String businessNumber,
        String businessName,
        String bankCode,
        String accountNumberMasked,
        String accountHolder,
        String rejectReason,
        LocalDateTime appliedAt
) {
}