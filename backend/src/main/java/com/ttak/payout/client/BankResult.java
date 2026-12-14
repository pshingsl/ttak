package com.ttak.payout.client;

import java.util.Objects;

/**
 * 은행 호출 결과. 지급 시도 상태(PayoutAttemptStatus)로 바로 옮길 수 있게 네 가지로만 나눈다 (POL-20, #12 12-2 결정).
 * HTTP 상태 코드와 은행 본문 해석은 BankClient.java 구현 안에만 둔다.
 *
 * | 결과       | 뜻                                      | 지급 시도 |
 * | SUCCEEDED | 송금됨 (거래 ID 있음)                      | SUCCEEDED |
 * | FAILED    | 확실히 송금 안 됨 (코드 있음)               | FAILED (횟수에 셈) |
 * | DEFERRED  | 은행이 받지 않음: 점검 중, 연결 자체가 안 됨  | DEFERRED (횟수에 안 셈, 다음 실행에 새 시도) |
 * | UNKNOWN   | 보냈는데 결과를 모름                        | UNKNOWN (다음 실행에 조회) |
 */
public record BankResult(Outcome outcome, String bankTransactionId, String code) {

    public enum Outcome { SUCCEEDED, FAILED, DEFERRED, UNKNOWN }

    /** 은행 응답 코드 (모의 은행 api.md 3.10과 우리가 붙이는 코드) */
    public static final String MAINTENANCE = "MAINTENANCE";
    public static final String CONNECTION_FAILED = "CONNECTION_FAILED";
    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String NOT_FOUND = "NOT_FOUND";

    public static BankResult succeeded(String bankTransactionId) {
        return new BankResult(Outcome.SUCCEEDED, Objects.requireNonNull(bankTransactionId), null);
    }

    public static BankResult failed(String code) {
        return new BankResult(Outcome.FAILED, null, Objects.requireNonNull(code));
    }

    public static BankResult deferred(String code) {
        return new BankResult(Outcome.DEFERRED, null, Objects.requireNonNull(code));
    }

    public static BankResult unknown() {
        return new BankResult(Outcome.UNKNOWN, null, null);
    }
}