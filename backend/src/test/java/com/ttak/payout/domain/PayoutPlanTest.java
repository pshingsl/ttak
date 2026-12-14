package com.ttak.payout.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 지급을 이번 실행에서 어떻게 할지 (POL-20). 핵심: 결과를 모르는 시도가 있으면 절대 새로 보내지 않는다 */
class PayoutPlanTest {

    private static final LocalDateTime T10 = LocalDateTime.of(2026, 12, 16, 10, 0);
    private static final LocalDateTime LOOK_UP_BEFORE = T10.plusMinutes(25);   // 10:30 실행, 5분 전 요청까지만 "멈춘 시도"
    private static final int P1_MAX = 1;

    @Test
    @DisplayName("[T-60] 시도가 없으면 1번 시도를 보낸다")
    void firstAttempt() {
        PayoutPlan plan = PayoutPlan.of(List.of(), P1_MAX, LOOK_UP_BEFORE);

        assertThat(plan.action()).isEqualTo(PayoutPlan.Action.SEND);
        assertThat(plan.newAttemptNo()).isEqualTo(1);
    }

    @Test
    @DisplayName("[T-63, POL-20] 응답 없음(UNKNOWN)이 있으면 새로 보내지 않고 그 시도를 조회")
    void unknownIsLookedUp() {
        PayoutAttempt unknown = attempt(1, PayoutAttemptStatus.UNKNOWN, T10);

        PayoutPlan plan = PayoutPlan.of(List.of(unknown), 3, LOOK_UP_BEFORE);

        assertThat(plan.action()).isEqualTo(PayoutPlan.Action.LOOK_UP);
        assertThat(plan.attemptToLookUp()).isSameAs(unknown);
    }

    @Test
    @DisplayName("[POL-20, #12 결정] 요청함(REQUESTED)은 오래됐으면 조회(앱이 멈춤), 방금이면 기다림(다른 실행이 보내는 중)")
    void requestedIsLookedUpOnlyWhenStale() {
        PayoutAttempt stale = attempt(1, PayoutAttemptStatus.REQUESTED, T10);
        PayoutAttempt fresh = attempt(1, PayoutAttemptStatus.REQUESTED, LOOK_UP_BEFORE.plusSeconds(1));

        assertThat(PayoutPlan.of(List.of(stale), P1_MAX, LOOK_UP_BEFORE).action()).isEqualTo(PayoutPlan.Action.LOOK_UP);
        assertThat(PayoutPlan.of(List.of(fresh), P1_MAX, LOOK_UP_BEFORE).action()).isEqualTo(PayoutPlan.Action.WAIT);
    }

    @Test
    @DisplayName("[T-54, POL-20 P1] 명확한 실패가 최대 횟수(P1 = 1)에 닿으면 관리자 확인 대기. 횟수가 남으면 다음 번호로 보냄")
    void failedAttempts() {
        List<PayoutAttempt> oneFailure = List.of(attempt(1, PayoutAttemptStatus.FAILED, T10));

        assertThat(PayoutPlan.of(oneFailure, P1_MAX, LOOK_UP_BEFORE).action()).isEqualTo(PayoutPlan.Action.GIVE_UP);
        PayoutPlan p2 = PayoutPlan.of(oneFailure, 3, LOOK_UP_BEFORE);   // P2 설정(3회)
        assertThat(p2.action()).isEqualTo(PayoutPlan.Action.SEND);
        assertThat(p2.newAttemptNo()).isEqualTo(2);
    }

    @Test
    @DisplayName("[FR-PAY-05, #12 결정] 점검 중(DEFERRED)은 횟수에 세지 않고 다음 번호로 다시 보낸다")
    void deferredDoesNotCount() {
        List<PayoutAttempt> attempts = List.of(
                attempt(1, PayoutAttemptStatus.DEFERRED, T10),
                attempt(2, PayoutAttemptStatus.DEFERRED, T10.plusMinutes(30)));

        PayoutPlan plan = PayoutPlan.of(attempts, P1_MAX, LOOK_UP_BEFORE.plusHours(1));

        assertThat(plan.action()).isEqualTo(PayoutPlan.Action.SEND);
        assertThat(plan.newAttemptNo()).isEqualTo(3);
    }

    @Test
    @DisplayName("[T-53] 성공한 시도가 있으면 무엇도 보내지 않고 완료 처리만 (실패 기록이 앞에 있어도)")
    void succeededWins() {
        List<PayoutAttempt> attempts = List.of(
                attempt(1, PayoutAttemptStatus.FAILED, T10),
                attempt(2, PayoutAttemptStatus.SUCCEEDED, T10.plusMinutes(30)));

        assertThat(PayoutPlan.of(attempts, P1_MAX, LOOK_UP_BEFORE).action()).isEqualTo(PayoutPlan.Action.SUCCEEDED);
    }

    @Test
    @DisplayName("최대 횟수 0 이하는 설정 오류")
    void rejectsZeroMax() {
        assertThatThrownBy(() -> PayoutPlan.of(List.of(), 0, LOOK_UP_BEFORE)).isInstanceOf(IllegalArgumentException.class);
    }

    /** 원하는 상태의 시도 (도메인 메서드로만 만든다) */
    private static PayoutAttempt attempt(int no, PayoutAttemptStatus status, LocalDateTime requestedAt) {
        PayoutAttempt a = PayoutAttempt.request(100L, no, requestedAt);
        switch (status) {
            case REQUESTED -> { }
            case UNKNOWN -> a.markUnknown();
            case SUCCEEDED -> a.succeed("MB-" + no, requestedAt);
            case FAILED -> a.fail("INVALID_ACCOUNT", requestedAt);
            case DEFERRED -> a.defer("MAINTENANCE", requestedAt);
        }
        return a;
    }
}