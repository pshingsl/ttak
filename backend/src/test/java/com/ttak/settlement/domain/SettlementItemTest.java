package com.ttak.settlement.domain;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.FeeVatRate;
import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 정산 항목의 금액 계산 (T-30, POL-04, POL-06, POL-07) */
class SettlementItemTest {

    private static final LocalDateTime CONFIRMED_AT = LocalDateTime.of(2026, 12, 11, 10, 0);
    private static final LocalDateTime PERIOD_START = LocalDateTime.of(2026, 12, 7, 0, 0);
    private static final FeeVatRate NO_VAT = new FeeVatRate(0);

    @Test
    @DisplayName("[POL-04] 판매 항목: 10,000원 요율 12% → 수수료 1,200, 부가세 0, 정산 8,800, 요율 기록, PAYABLE")
    void sale() {
        SettlementItem item = sale(Money.of(10_000), 1_200, NO_VAT);

        assertThat(item.getItemType()).isEqualTo(SettlementItemType.SALE);
        assertThat(item.getSaleAmount()).isEqualTo(Money.of(10_000));
        assertThat(item.getFeeAmount()).isEqualTo(Money.of(1_200));
        assertThat(item.getFeeVatAmount()).isEqualTo(Money.ZERO);
        assertThat(item.getSettleAmount()).isEqualTo(Money.of(8_800));
        assertThat(item.getFeeRate()).isEqualTo(FeeRate.ofBasisPoints(1_200));
        assertThat(item.getOrderItemId()).isEqualTo(900L);
        assertThat(item.getSellerOrderId()).isNull();
        assertThat(item.getStatus()).isEqualTo(SettlementItemStatus.PAYABLE);
        assertThat(item.getConfirmedAt()).isEqualTo(CONFIRMED_AT);
        assertThat(item.getOriginPeriodStart()).isEqualTo(PERIOD_START);
    }

    @Test
    @DisplayName("[POL-04] 원 미만 버림: 9,999원 × 3 = 29,997원, 10% → 2,999.7 → 수수료 2,999, 정산 26,998")
    void feeFloors() {
        SettlementItem item = sale(Money.of(29_997), 1_000, NO_VAT);

        assertThat(item.getFeeAmount()).isEqualTo(Money.of(2_999));
        assertThat(item.getSettleAmount()).isEqualTo(Money.of(26_998));
    }

    @Test
    @DisplayName("[POL-06, 10-4 결정] 부가세 10%로 바꾸면: 11,990원 10% → 수수료 1,199, 부가세 119(버림), 정산 10,672")
    void withVat() {
        SettlementItem item = sale(Money.of(11_990), 1_000, new FeeVatRate(1_000));

        assertThat(item.getFeeAmount()).isEqualTo(Money.of(1_199));
        assertThat(item.getFeeVatAmount()).isEqualTo(Money.of(119));
        assertThat(item.getSettleAmount()).isEqualTo(Money.of(10_672));   // 11,990 - 1,199 - 119
    }

    @Test
    @DisplayName("[POL-07] 배송비 항목: 수수료·부가세 0, 요율 없음, 정산 금액 = 배송비")
    void shippingFee() {
        SettlementItem item = SettlementItem.forShippingFee(10L, 700L, Money.of(3_000), CONFIRMED_AT, PERIOD_START,
                CONFIRMED_AT);

        assertThat(item.getItemType()).isEqualTo(SettlementItemType.SHIPPING_FEE);
        assertThat(item.getSellerOrderId()).isEqualTo(700L);
        assertThat(item.getOrderItemId()).isNull();
        assertThat(item.getFeeAmount()).isEqualTo(Money.ZERO);
        assertThat(item.getFeeVatAmount()).isEqualTo(Money.ZERO);
        assertThat(item.getSettleAmount()).isEqualTo(Money.of(3_000));
        assertThat(item.getFeeRate()).isNull();
    }

    @Test
    @DisplayName("[V9 ck_settlement_item_sign] 0원 이하의 판매·배송비 항목은 만들 수 없다 (무료배송은 부르는 쪽이 건너뜀)")
    void rejectsNonPositive() {
        assertThatThrownBy(() -> sale(Money.ZERO, 1_200, NO_VAT)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SettlementItem.forShippingFee(10L, 700L, Money.ZERO, CONFIRMED_AT, PERIOD_START,
                CONFIRMED_AT)).isInstanceOf(IllegalArgumentException.class);
    }

    private static SettlementItem sale(Money amount, int rateBps, FeeVatRate vat) {
        return SettlementItem.forSale(10L, 900L, amount, FeeRate.ofBasisPoints(rateBps), vat, CONFIRMED_AT,
                PERIOD_START, CONFIRMED_AT);
    }
}