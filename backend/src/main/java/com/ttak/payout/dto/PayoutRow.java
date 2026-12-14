package com.ttak.payout.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 관리자 지급 조회의 한 줄 (PayoutMapper.xml payoutRowMap). 지급 + 판매자 상호.
 * 계좌 정보는 없다 (상세에서 정산 기능에 따로 물어봄, 가린 값만)
 */
public record PayoutRow(long payoutId, long settlementId, long sellerId, String businessName, long amount,
                        LocalDate payoutDate, String status, LocalDateTime paidAt,
                        LocalDateTime createdAt, LocalDateTime updatedAt) {
}