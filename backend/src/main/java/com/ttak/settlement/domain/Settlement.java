package com.ttak.settlement.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 정산 (ERD settlement). 판매자 한 명의 정산 기간 하나.
 * 1차 확정(T-40)이 PENDING으로 만들고, 2차 확정(T-41, 11-2)이 CONFIRMED로 바꾼다. CONFIRMED 이후 금액은 고치지 않는다 (POL-27).
 *
 * [금액] 정산 항목을 종류별로 더한다 (ck_settlement_payout_amount)
 *   판매 합계   = 판매·배송비·환불 차감·배송비 환불 항목의 판매 금액 합
 *   수수료 합계 = 같은 항목들의 수수료 합,  부가세 합계도 같음
 *   조정 합계   = 조정 항목의 정산 금액 합 (P2),  이월 = 이월 항목의 정산 금액 합 (P2)
 *   최종 금액   = 판매 - 수수료 - 부가세 + 조정 + 이월  (= 모든 항목의 정산 금액 합과 같아야 한다)
 */
@Getter
public class Settlement {

    private Long settlementId;
    private Long sellerId;
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;
    private SettlementStatus status;
    private Money totalSaleAmount;
    private Money totalFeeAmount;
    private Money totalFeeVatAmount;
    private Money totalAdjustmentAmount;
    private Money carryOverAmount;
    private Money payoutAmount;
    private LocalDateTime firstConfirmedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Settlement() {
    }

    /**
     * T-40 1차 확정 (FR-STL-01, POL-16): 판매자의 정산 대기 항목을 모아 정산 예정을 만든다.
     * 예: 판매 10,000(수수료 1,200) + 판매 20,000(수수료 2,400) + 배송비 3,000 → 판매 33,000, 수수료 3,600, 최종 29,400
     *
     * @param items 이 정산에 넣을 항목들 (그 판매자의 PAYABLE이고 마감 이전, 서비스가 잠그고 읽은 것). 비어 있으면 안 된다
     */
    public static Settlement firstConfirm(long sellerId, SettlementPeriod period, List<SettlementItem> items,
                                          LocalDateTime now) {
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(now, "now");
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("정산할 항목이 없습니다: sellerId=" + sellerId);
        }

        Money sale = Money.ZERO;
        Money fee = Money.ZERO;
        Money vat = Money.ZERO;
        Money adjustment = Money.ZERO;
        Money carryOver = Money.ZERO;
        Money itemSum = Money.ZERO;   // 검산용: 모든 항목의 정산 금액 합
        for (SettlementItem item : items) {
            if (item.getSellerId() != sellerId) {   // 다른 판매자 항목이 섞이면 남의 돈을 정산함
                throw new IllegalArgumentException("다른 판매자의 정산 항목: settlementItemId=" + item.getSettlementItemId());
            }
            switch (item.getItemType()) {
                case SALE, SHIPPING_FEE, REFUND_DEDUCTION, SHIPPING_FEE_REFUND -> {
                    sale = sale.plus(item.getSaleAmount());
                    fee = fee.plus(item.getFeeAmount());
                    vat = vat.plus(item.getFeeVatAmount());
                }
                case ADJUSTMENT -> adjustment = adjustment.plus(item.getSettleAmount());
                case CARRY_OVER -> carryOver = carryOver.plus(item.getSettleAmount());
            }
            itemSum = itemSum.plus(item.getSettleAmount());
        }
        Money payout = sale.minus(fee).minus(vat).plus(adjustment).plus(carryOver);
        if (!payout.equals(itemSum)) {
            // 항목 하나하나는 V9 CHECK(정산 = 판매 - 수수료 - 부가세)를 지켜서, 여기가 다르면 계산 코드가 틀린 것
            throw new IllegalStateException("정산 금액이 항목 합과 다릅니다: sellerId=" + sellerId);
        }

        Settlement settlement = new Settlement();
        settlement.sellerId = sellerId;
        settlement.periodStart = period.start();
        settlement.periodEnd = period.end();
        settlement.status = SettlementStatus.PENDING;
        settlement.totalSaleAmount = sale;
        settlement.totalFeeAmount = fee;
        settlement.totalFeeVatAmount = vat;
        settlement.totalAdjustmentAmount = adjustment;
        settlement.carryOverAmount = carryOver;
        settlement.payoutAmount = payout;
        settlement.firstConfirmedAt = now;
        settlement.createdAt = now;
        settlement.updatedAt = now;
        return settlement;
    }
}