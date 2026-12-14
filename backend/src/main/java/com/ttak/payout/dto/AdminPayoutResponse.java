package com.ttak.payout.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 관리자 지급 목록의 한 줄 (api.md 4.16, FR-PAY-01). paidAt은 완료 전이면 null */
public record AdminPayoutResponse(long payoutId, long settlementId, long sellerId, String businessName, long amount,
                                  LocalDate payoutDate, String status, LocalDateTime paidAt,
                                  LocalDateTime updatedAt) {

    public static AdminPayoutResponse from(PayoutRow row) {
        return new AdminPayoutResponse(row.payoutId(), row.settlementId(), row.sellerId(), row.businessName(),
                row.amount(), row.payoutDate(), row.status(), row.paidAt(), row.updatedAt());
    }
}