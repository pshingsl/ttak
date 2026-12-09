package com.ttak.order.domain;

import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PgPaymentTest {

    private static final OrderNo ORDER_NO =
            OrderNo.issue(LocalDate.of(2026, 12, 7), UUID.fromString("3f2a9c0b-1d4e-4f5a-8b7c-6d5e4f3a2b1c"));
    private static final OrderNo OTHER_ORDER_NO =
            OrderNo.issue(LocalDate.of(2026, 12, 7), UUID.fromString("00000000-0000-4000-8000-000000000001"));
    private static final LocalDateTime APPROVED_AT = LocalDateTime.of(2026, 12, 7, 10, 0, 5);

    @Test
    @DisplayName("[S-01] 승인 상태 + 주문번호·금액이 같을 때만 이 주문의 승인이다")
    void approvedOnlyWhenEverythingMatches() {
        PgPayment approved = new PgPayment("tgen_key", ORDER_NO.value(), PgPaymentStatus.APPROVED,
                Money.of(36_000), APPROVED_AT);

        assertThat(approved.isApprovedFor(ORDER_NO, Money.of(36_000))).isTrue();
        assertThat(approved.isApprovedFor(OTHER_ORDER_NO, Money.of(36_000))).isFalse();   // 다른 주문의 결제
        assertThat(approved.isApprovedFor(ORDER_NO, Money.of(35_000))).isFalse();         // 금액이 다름
    }

    @Test
    @DisplayName("[S-01] 주문번호·금액이 같아도 승인 전이거나 취소된 결제는 승인이 아니다")
    void notApprovedWhenStatusDiffers() {
        PgPayment pending = new PgPayment("tgen_key", ORDER_NO.value(), PgPaymentStatus.PENDING, Money.of(36_000), null);
        PgPayment closed = new PgPayment("tgen_key", ORDER_NO.value(), PgPaymentStatus.CLOSED, Money.of(36_000), APPROVED_AT);

        assertThat(pending.isApprovedFor(ORDER_NO, Money.of(36_000))).isFalse();
        assertThat(closed.isApprovedFor(ORDER_NO, Money.of(36_000))).isFalse();
    }

    @Test
    @DisplayName("[10장] toString에 paymentKey가 없다")
    void toStringHidesPaymentKey() {
        PgPayment payment = new PgPayment("tgen_secret_looking_key", ORDER_NO.value(), PgPaymentStatus.APPROVED,
                Money.of(36_000), APPROVED_AT);

        assertThat(payment.toString()).doesNotContain("tgen_secret_looking_key");
    }
}