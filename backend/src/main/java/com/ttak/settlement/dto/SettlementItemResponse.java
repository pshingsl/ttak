package com.ttak.settlement.dto;

import java.time.LocalDateTime;

/** 정산 상세의 정산 항목 (api.md 4.14) */
public record SettlementItemResponse(long settlementItemId, String itemType, String productName,
                                     long saleAmount, Integer feeRateBps, long feeAmount, long feeVatAmount,
                                     long settleAmount, LocalDateTime confirmedAt) {

    public static SettlementItemResponse from(SettlementItemRow row) {
        return new SettlementItemResponse(row.settlementItemId(), row.itemType(), row.productName(),
                row.saleAmount(), row.feeRateBps(), row.feeAmount(), row.feeVatAmount(),
                row.settleAmount(), row.confirmedAt());
    }
}