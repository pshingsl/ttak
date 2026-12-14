package com.ttak.payout.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 지급 시도 (ERD payout_attempt, POL-20, state-machines.md 7장). 은행에 한 번 보내는 단위.
 * 멱등 키는 "지급ID-시도번호" (ck_payout_attempt_key). 같은 키로 다시 보내면 은행이 앞 결과를 돌려주므로,
 * 새로 보내려면 새 시도(새 번호, 새 키)를 만든다.
 */
@Getter
public class PayoutAttempt {

    private Long payoutAttemptId;
    private Long payoutId;
    private int attemptNo;
    private String idempotencyKey;
    private PayoutAttemptStatus status;
    private String bankResponseCode;
    private String bankTransactionId;
    private LocalDateTime requestedAt;
    private LocalDateTime respondedAt;

    /** MyBatis 전용 */
    private PayoutAttempt() {
    }

    /** T-60 새 시도. 은행 호출 전에 저장하고 커밋한다 (conventions.md 17장 "외부 호출이 있는 배치") */
    public static PayoutAttempt request(long payoutId, int attemptNo, LocalDateTime now) {
        if (attemptNo < 1) {
            throw new IllegalArgumentException("시도 번호는 1부터입니다: " + attemptNo);
        }
        PayoutAttempt attempt = new PayoutAttempt();
        attempt.payoutId = payoutId;
        attempt.attemptNo = attemptNo;
        attempt.idempotencyKey = keyOf(payoutId, attemptNo);
        attempt.status = PayoutAttemptStatus.REQUESTED;
        attempt.requestedAt = Objects.requireNonNull(now, "now");
        return attempt;
    }

    /** 멱등 키 형식 "지급ID-시도번호" (POL-20). DB의 ck_payout_attempt_key와 같아야 한다 */
    public static String keyOf(long payoutId, int attemptNo) {
        return payoutId + "-" + attemptNo;
    }

    /** T-61, T-63 성공. 은행 응답 또는 결과 조회에서 */
    public void succeed(String bankTransactionId, LocalDateTime now) {
        requireOutcomeUnknown("성공");
        this.status = PayoutAttemptStatus.SUCCEEDED;
        this.bankTransactionId = requireText(bankTransactionId, "bankTransactionId");
        this.respondedAt = Objects.requireNonNull(now, "now");
    }

    /** T-61, T-63 명확한 실패. 결과 조회에서 "기록 없음"(404)도 실패다 (POL-20) */
    public void fail(String bankResponseCode, LocalDateTime now) {
        requireOutcomeUnknown("실패");
        this.status = PayoutAttemptStatus.FAILED;
        this.bankResponseCode = requireText(bankResponseCode, "bankResponseCode");
        this.respondedAt = Objects.requireNonNull(now, "now");
    }

    /** T-61 은행 점검 중. 보낸 직후의 응답에서만 (조회는 성공·실패·기록 없음만 돌려줌) */
    public void defer(String bankResponseCode, LocalDateTime now) {
        if (status != PayoutAttemptStatus.REQUESTED) {
            throw new IllegalStateException("보낸 직후의 시도만 점검 중이 될 수 있습니다: " + idempotencyKey + ", status=" + status);
        }
        this.status = PayoutAttemptStatus.DEFERRED;
        this.bankResponseCode = requireText(bankResponseCode, "bankResponseCode");
        this.respondedAt = Objects.requireNonNull(now, "now");
    }

    /** T-62 응답 없음 (제한 시간 초과). 결과는 다음 실행에서 조회한다 */
    public void markUnknown() {
        if (status != PayoutAttemptStatus.REQUESTED) {
            throw new IllegalStateException("보낸 시도만 응답 없음이 될 수 있습니다: " + idempotencyKey + ", status=" + status);
        }
        this.status = PayoutAttemptStatus.UNKNOWN;
    }

    private void requireOutcomeUnknown(String what) {
        if (!status.isOutcomeUnknown()) {
            throw new IllegalStateException("결과가 이미 정해진 시도는 " + what + "로 바꿀 수 없습니다: "
                    + idempotencyKey + ", status=" + status);
        }
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + "가 없습니다");
        }
        return value;
    }
}