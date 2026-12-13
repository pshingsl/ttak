package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 판매자 정산 내역의 한 줄 (api.md 4.13). 금액은 long(원).
 * totalFeeVatAmount는 api.md 예시에 없던 칸인데 넣었다: 없으면 화면에서 합계가 맞지 않는다
 * (payoutAmount = 판매 - 수수료 - 수수료 부가세 + 조정 + 이월, ck_settlement_payout_amount)
 */
public record SettlementResponse(long settlementId, LocalDateTime periodStart, LocalDateTime periodEnd,
                                 long totalSaleAmount, long totalFeeAmount, long totalFeeVatAmount,
                                 long totalAdjustmentAmount, long carryOverAmount, long payoutAmount,
                                 LocalDate payoutDate, String status) {

    public static SettlementResponse from(SettlementRow row) {
        return new SettlementResponse(row.settlementId(), row.periodStart(), row.periodEnd(),
                row.totalSaleAmount(), row.totalFeeAmount(), row.totalFeeVatAmount(),
                row.totalAdjustmentAmount(), row.carryOverAmount(), row.payoutAmount(),
                row.payoutDate(), row.status());
    }
}