package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** state-machines.md 1장, 2장의 전이 표를 그대로 옮긴 테스트 (구현 규칙 4: 허용 하나 이상, 불허 하나 이상) */
class PaymentStatusTest {

    @ParameterizedTest(name = "{0} → {1} : {2}")
    @CsvSource({
            "READY, APPROVED, true",            // T-02
            "READY, FAILED, true",              // T-03
            "APPROVED, CANCELED, true",         // T-05 (P2)
            "APPROVED, FAILED, false",          // 승인된 결제는 실패가 될 수 없다
            "FAILED, APPROVED, false",          // 최종 상태
            "READY, CANCELED, false"
    })
    @DisplayName("[T-01~T-05] 결제 상태 전이 표")
    void paymentTransitions(PaymentStatus from, PaymentStatus to, boolean allowed) {
        assertThat(from.canChangeTo(to)).isEqualTo(allowed);
    }

    @ParameterizedTest(name = "{0} → {1} : {2}")
    @CsvSource({
            "PAYMENT_PENDING, PAID, true",       // T-11
            "PAYMENT_PENDING, CANCELED, true",   // T-12
            "PAID, SHIPPED, true",               // T-13
            "PAYMENT_PENDING, SHIPPED, false",   // 결제 전에 발송할 수 없다
            "CANCELED, PAID, false",             // 최종 상태
            "DELIVERED, SHIPPED, false"
    })
    @DisplayName("[T-10~T-15] 판매자별 주문 상태 전이 표")
    void sellerOrderTransitions(SellerOrderStatus from, SellerOrderStatus to, boolean allowed) {
        assertThat(from.canChangeTo(to)).isEqualTo(allowed);
    }

    @Test
    @DisplayName("[9-6] 내 주문에 보이는 결제는 한 번이라도 결제된 것만 (READY·FAILED는 결제 시도)")
    void visibleToBuyer() {
        assertThat(PaymentStatus.visibleToBuyer())
                .containsExactly(PaymentStatus.APPROVED, PaymentStatus.PARTIAL_CANCELED, PaymentStatus.CANCELED);
    }
}