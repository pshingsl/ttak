package com.ttak.order.domain;

import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SellerAmountTest {

    private static final long SELLER = 1L;

    @Test
    @DisplayName("[POL-07] 같은 판매자 상품 여러 개: 상품 금액은 합, 배송비는 가장 큰 하나 (수량과 무관)")
    void maxShippingFeeAndSumOfItems() {
        // given: 지갑 10,000 × 2 (배송비 3,000), 벨트 5,000 × 1 (배송비 2,500)
        List<OrderLine> lines = List.of(
                new OrderLine(10L, SELLER, Money.of(10_000), 2, Money.of(3_000)),
                new OrderLine(11L, SELLER, Money.of(5_000), 1, Money.of(2_500)));

        // when
        SellerAmount amount = SellerAmount.of(lines);

        // then
        assertThat(amount.itemAmount()).isEqualTo(Money.of(25_000));
        assertThat(amount.shippingFee()).isEqualTo(Money.of(3_000));
        assertThat(amount.total()).isEqualTo(Money.of(28_000));
    }

    @Test
    @DisplayName("[POL-07] 모두 무료 배송이면 배송비 0원")
    void freeShipping() {
        SellerAmount amount = SellerAmount.of(List.of(new OrderLine(10L, SELLER, Money.of(8_000), 3, Money.ZERO)));

        assertThat(amount.shippingFee()).isEqualTo(Money.ZERO);
        assertThat(amount.total()).isEqualTo(Money.of(24_000));
    }

    @Test
    @DisplayName("줄이 없으면 우리 코드의 실수라 예외")
    void emptyLinesThrow() {
        assertThatThrownBy(() -> SellerAmount.of(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[POL-01] 판매자가 다른 줄이 섞이면 예외 (판매자별 주문은 판매자 하나)")
    void mixedSellersThrow() {
        List<OrderLine> lines = List.of(
                new OrderLine(10L, SELLER, Money.of(10_000), 1, Money.of(3_000)),
                new OrderLine(20L, 2L, Money.of(10_000), 1, Money.of(3_000)));

        assertThatThrownBy(() -> SellerAmount.of(lines)).isInstanceOf(IllegalArgumentException.class);
    }
}