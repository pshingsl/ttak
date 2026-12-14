package com.ttak.payout.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 지급 시도의 상태 전이 (state-machines.md 7장, T-60 ~ T-63) */
class PayoutAttemptTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 10, 0);

    @Test
    @DisplayName("[T-60, POL-20] 새 시도는 REQUESTED, 멱등 키는 지급ID-시도번호")
    void request() {
        PayoutAttempt attempt = PayoutAttempt.request(100L, 2, NOW);

        assertThat(attempt.getStatus()).isEqualTo(PayoutAttemptStatus.REQUESTED);
        assertThat(attempt.getIdempotencyKey()).isEqualTo("100-2");
        assertThat(attempt.getRequestedAt()).isEqualTo(NOW);
        assertThat(attempt.getRespondedAt()).isNull();
        assertThatThrownBy(() -> PayoutAttempt.request(100L, 0, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[T-61] 보낸 직후 응답으로 성공·실패·점검 중")
    void respond() {
        PayoutAttempt ok = PayoutAttempt.request(1L, 1, NOW);
        ok.succeed("MB-1", NOW.plusSeconds(1));
        assertThat(ok.getStatus()).isEqualTo(PayoutAttemptStatus.SUCCEEDED);
        assertThat(ok.getBankTransactionId()).isEqualTo("MB-1");
        assertThat(ok.getRespondedAt()).isEqualTo(NOW.plusSeconds(1));

        PayoutAttempt failed = PayoutAttempt.request(1L, 1, NOW);
        failed.fail("INVALID_ACCOUNT", NOW);
        assertThat(failed.getStatus()).isEqualTo(PayoutAttemptStatus.FAILED);
        assertThat(failed.getBankResponseCode()).isEqualTo("INVALID_ACCOUNT");

        PayoutAttempt deferred = PayoutAttempt.request(1L, 1, NOW);
        deferred.defer("MAINTENANCE", NOW);
        assertThat(deferred.getStatus()).isEqualTo(PayoutAttemptStatus.DEFERRED);
    }

    @Test
    @DisplayName("[T-62, T-63] 응답 없음 → UNKNOWN, 결과 조회로 성공 또는 실패(기록 없음 포함). 조회로는 점검 중이 될 수 없다")
    void unknownThenLookUp() {
        PayoutAttempt attempt = PayoutAttempt.request(1L, 1, NOW);
        attempt.markUnknown();
        assertThat(attempt.getStatus()).isEqualTo(PayoutAttemptStatus.UNKNOWN);
        assertThat(attempt.getRespondedAt()).isNull();

        assertThatThrownBy(() -> attempt.defer("MAINTENANCE", NOW)).isInstanceOf(IllegalStateException.class);
        attempt.succeed("MB-2", NOW.plusMinutes(30));
        assertThat(attempt.getStatus()).isEqualTo(PayoutAttemptStatus.SUCCEEDED);

        PayoutAttempt notFound = PayoutAttempt.request(1L, 2, NOW);
        notFound.markUnknown();
        notFound.fail("NOT_FOUND", NOW.plusMinutes(30));
        assertThat(notFound.getStatus()).isEqualTo(PayoutAttemptStatus.FAILED);
    }

    @Test
    @DisplayName("[■ 최종 상태] 결과가 정해진 시도는 다시 바꿀 수 없다 (성공을 실패로 덮어쓰면 송금 기록이 사라짐)")
    void resolvedAttemptIsFinal() {
        PayoutAttempt ok = PayoutAttempt.request(1L, 1, NOW);
        ok.succeed("MB-1", NOW);

        assertThatThrownBy(() -> ok.fail("NOT_FOUND", NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(ok::markUnknown).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ok.succeed("MB-9", NOW)).isInstanceOf(IllegalStateException.class);
    }
}