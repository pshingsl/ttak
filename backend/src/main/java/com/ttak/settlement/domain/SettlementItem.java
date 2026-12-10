package com.ttak.settlement.domain;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.FeeVatRate;
import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 정산 항목 (ERD settlement_item). 정산의 원장: 한 번 만든 금액은 고치지 않고, 바뀔 일이 생기면 새 항목을 추가한다.
 * 종류마다 생성 메서드가 따로 있고, 그 안에서 V9 CHECK와 같은 규칙을 지켜 만든다 (DB는 마지막 안전장치).
 *
 * 금액 관계 (POL-04, POL-06): 정산 금액 = 판매 금액 - 수수료 - 수수료 부가세 (ck_settlement_item_settle_amount)
 */
@Getter
public class SettlementItem {

    private Long settlementItemId;
    private Long sellerId;
    private SettlementItemType itemType;
    private Long orderItemId;
    private Long sellerOrderId;
    private Money saleAmount;
    private Money feeAmount;
    private Money feeVatAmount;
    private Money settleAmount;
    private FeeRate feeRate;
    private LocalDateTime confirmedAt;
    private LocalDateTime originPeriodStart;
    private SettlementItemStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private SettlementItem() {
    }

    /**
     * T-30 판매 항목 (구매 확정 때, FR-CNF-05).
     * 예: 10,000원, 요율 12%, 부가세 0% → 수수료 1,200, 부가세 0, 정산 8,800
     *     9,999원 × 3 = 29,997원, 요율 10% → 수수료 2,999.7 → 2,999 (원 미만 버림, POL-04)
     *
     * @param feeRate 주문 상품에 저장된 주문 시점 요율 (POL-05). 다시 찾지 않는다
     */
    public static SettlementItem forSale(long sellerId, long orderItemId, Money saleAmount, FeeRate feeRate,
                                         FeeVatRate vatRate, LocalDateTime confirmedAt,
                                         LocalDateTime originPeriodStart, LocalDateTime now) {
        Objects.requireNonNull(feeRate, "feeRate");
        Objects.requireNonNull(vatRate, "vatRate");
        if (!saleAmount.isPositive()) {   // ck_settlement_item_sign
            throw new IllegalArgumentException("판매 금액은 0보다 커야 합니다: orderItemId=" + orderItemId);
        }
        Money fee = feeRate.feeOf(saleAmount);
        Money vat = vatRate.vatOf(fee);

        SettlementItem item = base(sellerId, SettlementItemType.SALE, confirmedAt, originPeriodStart, now);
        item.orderItemId = orderItemId;
        item.saleAmount = saleAmount;
        item.feeAmount = fee;
        item.feeVatAmount = vat;
        item.settleAmount = saleAmount.minus(fee).minus(vat);
        item.feeRate = feeRate;
        return item;
    }

    /**
     * T-30 배송비 항목 (판매자별 주문의 첫 구매 확정 때, POL-07). 수수료·부가세 없음, 요율 없음.
     * 정산 기준 시각은 그 첫 상품의 구매 확정 시각이다.
     * 배송비가 0원(무료배송)이면 만들지 않는다 (10-4 결정) → 부르는 쪽이 확인하고, 여기서는 0원이면 실수로 본다
     */
    public static SettlementItem forShippingFee(long sellerId, long sellerOrderId, Money shippingFee,
                                                LocalDateTime confirmedAt, LocalDateTime originPeriodStart,
                                                LocalDateTime now) {
        if (!shippingFee.isPositive()) {   // ck_settlement_item_sign
            throw new IllegalArgumentException("배송비 항목은 0원보다 커야 합니다: sellerOrderId=" + sellerOrderId);
        }
        SettlementItem item = base(sellerId, SettlementItemType.SHIPPING_FEE, confirmedAt, originPeriodStart, now);
        item.sellerOrderId = sellerOrderId;
        item.saleAmount = shippingFee;
        item.feeAmount = Money.ZERO;
        item.feeVatAmount = Money.ZERO;
        item.settleAmount = shippingFee;
        return item;   // feeRate는 null (ck_settlement_item_fee_rate)
    }

    private static SettlementItem base(long sellerId, SettlementItemType type, LocalDateTime confirmedAt,
                                       LocalDateTime originPeriodStart, LocalDateTime now) {
        SettlementItem item = new SettlementItem();
        item.sellerId = sellerId;
        item.itemType = type;
        item.confirmedAt = Objects.requireNonNull(confirmedAt, "confirmedAt");
        item.originPeriodStart = Objects.requireNonNull(originPeriodStart, "originPeriodStart");
        item.status = SettlementItemStatus.PAYABLE;
        item.createdAt = Objects.requireNonNull(now, "now");
        item.updatedAt = now;
        return item;
    }
}