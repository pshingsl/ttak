package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 관리자 정산 목록의 한 줄 (api.md 4.16): 판매자 정산 내역(4.13) + 판매자 ID·상호 */
public record AdminSettlementResponse(long settlementId, long sellerId, String businessName,
                                      LocalDateTime periodStart, LocalDateTime periodEnd,
                                      long totalSaleAmount, long totalFeeAmount, long totalFeeVatAmount,
                                      long totalAdjustmentAmount, long carryOverAmount, long payoutAmount,
                                      LocalDate payoutDate, String status) {

    public static AdminSettlementResponse from(SettlementRow row) {
        return new AdminSettlementResponse(row.settlementId(), row.sellerId(), row.businessName(),
                row.periodStart(), row.periodEnd(),
                row.totalSaleAmount(), row.totalFeeAmount(), row.totalFeeVatAmount(),
                row.totalAdjustmentAmount(), row.carryOverAmount(), row.payoutAmount(),
                row.payoutDate(), row.status());
    }
}