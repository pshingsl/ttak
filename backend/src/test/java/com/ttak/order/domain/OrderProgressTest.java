package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 내 주문 목록의 진행 상태 (FR-ORD-08, api.md 4.8-1, 2026-12-24 결정).
 * 한 주문(결제)에 판매자별 주문이 여럿이면 **가장 뒤처진 것**을 보여준다.
 * 결과 모름 결제(READY + 키)는 판매자별 주문이 아직 결제 전이라 따로 PAYMENT_CHECKING (2026-12-25 결정).
 */
class OrderProgressTest {

    @Test
    @DisplayName("[FR-ORD-10, 2026-12-25] 결제가 아직 READY(결과 모름)면 판매자별 주문 개수와 상관없이 결제 확인 중")
    void checkingWhenPaymentReady() {
        // 결과 모름 결제의 판매자별 주문은 모두 결제 전(PAYMENT_PENDING)이라 개수가 0이다. CANCELED로 보이면 안 된다
        assertThat(OrderProgress.of(PaymentStatus.READY, 0, 0, 0, 0)).isEqualTo(OrderProgress.PAYMENT_CHECKING);
    }

    @Test
    @DisplayName("[FR-ORD-08] 발송 전(PAID)인 판매자 주문이 하나라도 있으면 상품 준비 중")
    void preparingWhenAnyPaid() {
        // 판매자 A는 발송, B는 아직 → 가장 뒤처진 B 기준
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 1, 1, 0, 0)).isEqualTo(OrderProgress.PREPARING);
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 2, 0, 0, 0)).isEqualTo(OrderProgress.PREPARING);
    }

    @Test
    @DisplayName("[FR-ORD-08] 발송 전은 없고 배송 중(SHIPPED)이 있으면 배송 중")
    void shippingWhenAnyShipped() {
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 0, 1, 1, 1)).isEqualTo(OrderProgress.SHIPPING);
    }

    @Test
    @DisplayName("[FR-CNF-01] 모두 배송 완료이고 확정할 상품이 남았으면 배송 완료(구매 확정 대기)")
    void deliveredWhenConfirmableLeft() {
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 0, 0, 2, 1)).isEqualTo(OrderProgress.DELIVERED);
    }

    @Test
    @DisplayName("[FR-CNF-01] 모두 배송 완료이고 확정할 상품이 없으면 구매 확정")
    void confirmedWhenNothingLeft() {
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 0, 0, 2, 0)).isEqualTo(OrderProgress.CONFIRMED);
    }

    @Test
    @DisplayName("[P2 대비] 진행 중인 판매자 주문이 하나도 없으면(모두 취소) 취소")
    void canceledWhenNothingActive() {
        assertThat(OrderProgress.of(PaymentStatus.APPROVED, 0, 0, 0, 0)).isEqualTo(OrderProgress.CANCELED);
    }

    @Test
    @DisplayName("음수 개수는 데이터가 깨진 것이라 바로 실패")
    void rejectsNegative() {
        assertThatThrownBy(() -> OrderProgress.of(PaymentStatus.APPROVED, -1, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OrderProgress.of(PaymentStatus.APPROVED, 0, 0, 0, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("확정할 상품은 배송 완료된 판매자 주문 안에만 있다. 배송 완료가 없는데 확정할 상품이 있으면 데이터가 깨진 것")
    void confirmableNeedsDelivered() {
        assertThatThrownBy(() -> OrderProgress.of(PaymentStatus.APPROVED, 0, 0, 0, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
