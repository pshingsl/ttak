package com.ttak.payout.client;

/**
 * 모의 은행과 주고받는 JSON (api.md 3.10).
 */
final class MockBankBody {

    private MockBankBody() {
    }

    /** 송금 요청 본문. [toString을 직접 쓴 이유] 계좌번호 원문과 예금주가 들어 있다 */
    record TransferBody(String bankCode, String accountNumber, String accountHolder, long amount) {
        @Override
        public String toString() {
            return "TransferBody[bankCode=" + bankCode + ", 계좌·예금주 가림, amount=" + amount + "]";
        }
    }

    /** 응답 본문. result: SUCCEEDED, FAILED, MAINTENANCE, NOT_FOUND, INVALID_REQUEST */
    record ResultBody(String result, String bankTransactionId, String code) {
    }
}