package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 판매자 정산 상세 (api.md 4.14): 4.13의 정산 정보 + 정산 항목 목록 */
public record SettlementDetailResponse(long settlementId, LocalDateTime periodStart, LocalDateTime periodEnd,
                                       long totalSaleAmount, long totalFeeAmount, long totalFeeVatAmount,
                                       long totalAdjustmentAmount, long carryOverAmount, long payoutAmount,
                                       LocalDate payoutDate, String status, List<SettlementItemResponse> items) {

    public static SettlementDetailResponse of(SettlementRow row, List<SettlementItemRow> items) {
        return new SettlementDetailResponse(row.settlementId(), row.periodStart(), row.periodEnd(),
                row.totalSaleAmount(), row.totalFeeAmount(), row.totalFeeVatAmount(),
                row.totalAdjustmentAmount(), row.carryOverAmount(), row.payoutAmount(),
                row.payoutDate(), row.status(), items.stream().map(SettlementItemResponse::from).toList());
    }
}