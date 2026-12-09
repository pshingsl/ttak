package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final LocalDateTime PG_APPROVED_AT = LocalDateTime.of(2026, 12, 7, 10, 0, 5);
    private static final Money TOTAL = Money.of(23_000);
    private static final String KEY = "tgen_key_0001";

    // =================================================================
    // decideConfirm (api.md 4.8 2~4단계)
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-05] 처음 요청이면 승인 요청, 같은 키가 저장돼 있으면 조회 먼저 (POL-39)")
    void readyDecisions() {
        Payment fresh = ready();
        assertThat(fresh.decideConfirm(KEY, TOTAL)).isEqualTo(ConfirmDecision.REQUEST_APPROVAL);

        Payment keySaved = ready();
        keySaved.attachPaymentKey(KEY, NOW);
        assertThat(keySaved.decideConfirm(KEY, TOTAL)).isEqualTo(ConfirmDecision.LOOKUP_FIRST);
    }

    @Test
    @DisplayName("[FR-ORD-05] 이미 승인된 결제를 같은 키로 다시 요청하면 이미 승인됨 (Toss를 다시 부르지 않음)")
    void alreadyApproved() {
        Payment approved = approved();

        assertThat(approved.decideConfirm(KEY, TOTAL)).isEqualTo(ConfirmDecision.ALREADY_APPROVED);
    }

    @Test
    @DisplayName("[FR-ORD-04] 요청 금액이 서버 금액과 다르면 409 PAYMENT_AMOUNT_MISMATCH")
    void amountMismatch() {
        assertError(() -> ready().decideConfirm(KEY, Money.of(22_999)), ErrorCode.PAYMENT_AMOUNT_MISMATCH);
    }

    @Test
    @DisplayName("[T-03] 실패한 결제에 다시 승인을 요청하면 409 PAYMENT_ALREADY_FAILED")
    void alreadyFailed() {
        Payment failed = ready();
        failed.fail("REJECT_CARD_COMPANY", NOW);

        assertError(() -> failed.decideConfirm(KEY, TOTAL), ErrorCode.PAYMENT_ALREADY_FAILED);
    }

    @Test
    @DisplayName("[9-4 약점 2] 저장된 키와 다른 키로 요청하면 409 PAYMENT_KEY_MISMATCH (대기·승인 모두)")
    void keyMismatch() {
        Payment keySaved = ready();
        keySaved.attachPaymentKey(KEY, NOW);

        assertError(() -> keySaved.decideConfirm("tgen_other_key", TOTAL), ErrorCode.PAYMENT_KEY_MISMATCH);
        assertError(() -> approved().decideConfirm("tgen_other_key", TOTAL), ErrorCode.PAYMENT_KEY_MISMATCH);
    }

    // =================================================================
    // 상태 변경 메서드
    // =================================================================

    @Test
    @DisplayName("[T-02] 승인하면 상태·승인 시각(Toss 값)이 바뀐다. 키 없이는 승인할 수 없다 (ck_payment_approved)")
    void approve() {
        Payment payment = approved();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(payment.getApprovedAt()).isEqualTo(PG_APPROVED_AT);

        assertThatThrownBy(() -> ready().approve(PG_APPROVED_AT, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("[T-03] 승인된 결제는 실패로 바꿀 수 없다 (최종 상태 규칙)")
    void approvedCannotFail() {
        assertThatThrownBy(() -> approved().fail("X", NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("[ERD] 실패 코드는 100자까지만 저장한다 (failure_code VARCHAR(100))")
    void failureCodeIsCut() {
        Payment payment = ready();
        payment.fail("C".repeat(150), NOW);

        assertThat(payment.getFailureCode()).hasSize(100);
    }

    // =================================================================

    private static Payment ready() {
        OrderNo orderNo = OrderNo.issue(LocalDate.of(2026, 12, 7), UUID.fromString("3f2a9c0b-1d4e-4f5a-8b7c-6d5e4f3a2b1c"));
        ShippingAddress address = new ShippingAddress("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null);
        return Payment.ready(orderNo, 1L, TOTAL, address, NOW);
    }

    private static Payment approved() {
        Payment payment = ready();
        payment.attachPaymentKey(KEY, NOW);
        payment.approve(PG_APPROVED_AT, NOW);
        return payment;
    }

    private static void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }
}