package com.ttak.order.domain;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderSheetTest {

    private static final FeeRate RATE = FeeRate.ofBasisPoints(1200);

    @Test
    @DisplayName("[POL-01, POL-07] 판매자별로 처음 나온 순서대로 묶고, 결제 금액은 판매자별 (상품 금액 + 최대 배송비)의 합")
    void groupsBySellerAndSumsTotal() {
        // given: A 지갑 10,000×2(3,000), B 컵 8,000×1(무료), A 벨트 5,000×1(2,500)
        List<OrderSheetLine> lines = List.of(
                line(1L, 10L, "지갑", 10_000, 3_000, 2),
                line(2L, 20L, "컵", 8_000, 0, 1),
                line(3L, 10L, "벨트", 5_000, 2_500, 1));

        // when
        OrderSheet sheet = OrderSheet.of(lines);

        // then: A = 25,000 + 3,000, B = 8,000 + 0 → 36,000
        assertThat(sheet.sellerGroups()).hasSize(2);
        assertThat(sheet.sellerGroups().get(0).sellerId()).isEqualTo(10L);
        assertThat(sheet.sellerGroups().get(0).lines()).extracting(OrderSheetLine::productId).containsExactly(1L, 3L);
        assertThat(sheet.sellerGroups().get(0).amount()).isEqualTo(new SellerAmount(Money.of(25_000), Money.of(3_000)));
        assertThat(sheet.sellerGroups().get(1).amount()).isEqualTo(new SellerAmount(Money.of(8_000), Money.ZERO));
        assertThat(sheet.totalAmount()).isEqualTo(Money.of(36_000));
    }

    @Test
    @DisplayName("[9-3] 주문명: 한 줄이면 상품명, 여러 줄이면 '첫 상품명 외 N건'")
    void orderName() {
        assertThat(OrderSheet.of(List.of(line(1L, 10L, "지갑", 10_000, 0, 1))).orderName()).isEqualTo("지갑");
        assertThat(OrderSheet.of(List.of(
                line(1L, 10L, "지갑", 10_000, 0, 1),
                line(2L, 20L, "컵", 8_000, 0, 1),
                line(3L, 10L, "벨트", 5_000, 0, 1))).orderName()).isEqualTo("지갑 외 2건");
    }

    @Test
    @DisplayName("[9-3] 주문명이 100자를 넘으면 ' 외 N건'은 남기고 상품명을 줄인다")
    void longOrderNameIsCut() {
        String longName = "가".repeat(100);

        String one = OrderSheet.of(List.of(line(1L, 10L, longName, 10_000, 0, 1))).orderName();
        String two = OrderSheet.of(List.of(
                line(1L, 10L, longName, 10_000, 0, 1),
                line(2L, 10L, "컵", 8_000, 0, 1))).orderName();

        assertThat(one).hasSize(OrderSheet.MAX_ORDER_NAME_LENGTH);
        assertThat(two).hasSize(OrderSheet.MAX_ORDER_NAME_LENGTH).endsWith(" 외 1건");
    }

    @Test
    @DisplayName("[S-08] 줄이 0개거나 51개면 코드 실수라 예외 (요청 검증이 먼저 막는다)")
    void lineCountLimit() {
        List<OrderSheetLine> tooMany = new ArrayList<>();
        for (long i = 1; i <= OrderSheet.MAX_LINES + 1; i++) {
            tooMany.add(line(i, 10L, "상품" + i, 1_000, 0, 1));
        }

        assertThatThrownBy(() -> OrderSheet.of(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OrderSheet.of(tooMany)).isInstanceOf(IllegalArgumentException.class);
    }

    private static OrderSheetLine line(long productId, long sellerId, String name, long price, long shippingFee,
                                       int quantity) {
        return new OrderSheetLine(productId, sellerId, "공방" + sellerId, name, 1L,
                Money.of(price), Money.of(shippingFee), quantity, RATE);
    }
}