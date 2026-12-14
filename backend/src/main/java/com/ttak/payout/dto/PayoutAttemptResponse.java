package com.ttak.payout.dto;

import com.ttak.payout.domain.PayoutAttempt;

import java.time.LocalDateTime;

/**
 * 지급 상세의 시도 한 줄 (api.md 4.16, FR-PAY-02, 03).
 *  - idempotencyKey: 은행에 보낸 멱등 키 (지급ID-시도번호). 은행에 문의할 때 쓰는 번호라 보여준다 (비밀값 아님)
 *  - bankResponseCode: 실패·점검 중이면 은행이 준 코드 (예: INVALID_ACCOUNT, MAINTENANCE), 아니면 null
 *  - bankTransactionId: 성공이면 은행 거래 번호, 아니면 null
 *  - respondedAt: 결과를 모르면(REQUESTED, UNKNOWN) null
 */
public record PayoutAttemptResponse(int attemptNo, String idempotencyKey, String status, String bankResponseCode,
                                    String bankTransactionId, LocalDateTime requestedAt, LocalDateTime respondedAt) {

    public static PayoutAttemptResponse from(PayoutAttempt attempt) {
        return new PayoutAttemptResponse(attempt.getAttemptNo(), attempt.getIdempotencyKey(),
                attempt.getStatus().name(), attempt.getBankResponseCode(), attempt.getBankTransactionId(),
                attempt.getRequestedAt(), attempt.getRespondedAt());
    }
}