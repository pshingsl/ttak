package com.ttak.payout.domain;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 지급 하나를 이번 실행에서 어떻게 할지 (POL-20, state-machines.md T-51 ~ T-54, T-60, T-63).
 * 지금까지의 시도 목록만 보고 정한다. 은행 호출과 저장은 서비스가 한다.
 *
 * 판단 순서 (앞에서 정해지면 끝):
 *  1. 성공한 시도가 있음                       → SUCCEEDED (지급 완료로 바꾸기만)
 *  2. 응답 없음(UNKNOWN) 시도가 있음            → LOOK_UP (그 시도의 결과를 은행에 조회)
 *  3. 요청함(REQUESTED) 시도가 있음
 *       요청한 지 오래됨(lookUpRequestedBefore 이전) → LOOK_UP (앱이 호출 중에 멈춘 경우)
 *       아직 얼마 안 됨                           → WAIT (다른 실행이 보내는 중일 수 있음. 이번에는 건드리지 않음)
 *  4. 명확한 실패가 최대 횟수 이상               → GIVE_UP (관리자 확인 대기)
 *  5. 그 밖 (시도 없음, 실패 횟수 남음, 점검 중)   → SEND (새 시도, 번호 = 지금까지 시도 수 + 1)
 * 점검 중(DEFERRED)은 횟수에 세지 않는다 (#12 결정으로 P1 포함, FR-PAY-05)
 *
 * @param attemptToLookUp LOOK_UP일 때만 값
 * @param newAttemptNo    SEND일 때만 값
 */
public record PayoutPlan(Action action, PayoutAttempt attemptToLookUp, Integer newAttemptNo) {

    public enum Action { SEND, LOOK_UP, WAIT, GIVE_UP, SUCCEEDED }

    /**
     * @param maxFailedAttempts      명확한 실패를 몇 번까지 받아들일지 (ttak.policy.payout-max-attempts, P1 = 1)
     * @param lookUpRequestedBefore  이 시각보다 먼저 요청한 REQUESTED 시도는 "멈춘 시도"로 보고 조회한다
     */
    public static PayoutPlan of(List<PayoutAttempt> attempts, int maxFailedAttempts, LocalDateTime lookUpRequestedBefore) {
        Objects.requireNonNull(lookUpRequestedBefore, "lookUpRequestedBefore");
        if (maxFailedAttempts < 1) {
            throw new IllegalArgumentException("최대 시도 횟수는 1 이상: " + maxFailedAttempts);
        }
        if (attempts.stream().anyMatch(a -> a.getStatus() == PayoutAttemptStatus.SUCCEEDED)) {
            return new PayoutPlan(Action.SUCCEEDED, null, null);
        }
        Optional<PayoutAttempt> unknown = first(attempts, PayoutAttemptStatus.UNKNOWN);
        if (unknown.isPresent()) {
            return new PayoutPlan(Action.LOOK_UP, unknown.get(), null);
        }
        Optional<PayoutAttempt> requested = first(attempts, PayoutAttemptStatus.REQUESTED);
        if (requested.isPresent()) {
            return requested.get().getRequestedAt().isBefore(lookUpRequestedBefore)
                    ? new PayoutPlan(Action.LOOK_UP, requested.get(), null)
                    : new PayoutPlan(Action.WAIT, null, null);
        }
        long failed = attempts.stream().filter(a -> a.getStatus() == PayoutAttemptStatus.FAILED).count();
        if (failed >= maxFailedAttempts) {
            return new PayoutPlan(Action.GIVE_UP, null, null);
        }
        return new PayoutPlan(Action.SEND, null, attempts.size() + 1);
    }

    private static Optional<PayoutAttempt> first(List<PayoutAttempt> attempts, PayoutAttemptStatus status) {
        return attempts.stream()
                .filter(a -> a.getStatus() == status)
                .min(Comparator.comparingInt(PayoutAttempt::getAttemptNo));
    }
}