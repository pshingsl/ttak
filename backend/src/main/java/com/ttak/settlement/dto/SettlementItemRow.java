package com.ttak.settlement.dto;

import java.time.LocalDateTime;

/**
 * 정산 상세의 정산 항목 한 줄 (SettlementItemMapper.xml settlementItemRowMap).
 * productName은 판매·환불 차감 항목만 (주문 상품의 주문 시점 상품명). 배송비 항목은 null.
 * feeRateBps는 요율로 계산한 항목만 (ck_settlement_item_fee_rate), 나머지는 null
 */
public record SettlementItemRow(long settlementItemId, String itemType, String productName,
                                long saleAmount, Integer feeRateBps, long feeAmount, long feeVatAmount,
                                long settleAmount, LocalDateTime confirmedAt) {
}