package com.ttak.mockbank.transfer.domain;

/**
 * 계좌번호 끝자리에 따른 모의 은행의 처리 (POL-19, api.md 3.10). 무작위가 아니라 규칙이라 테스트가 매번 같다.
 * | 끝자리 | 처리 |
 * | 999   | 실패 (INVALID_ACCOUNT), 기록함 |
 * | 888   | 성공으로 기록하고 응답만 늦게 보냄 (응답 없음 재현) |
 * | 777   | 점검 중, 기록하지 않음 (은행이 받지 않은 요청) |
 * | 그 외  | 성공, 기록함 |
 */
public enum TransferOutcome {
    SUCCEED,
    FAIL,
    SUCCEED_WITHOUT_RESPONSE,
    MAINTENANCE;

    /** 숫자만 남겨 끝 세 자리로 판단 (하이픈이 섞여 와도 같게) */
    public static TransferOutcome of(String accountNumber) {
        String digits = accountNumber.replaceAll("[^0-9]", "");
        if (digits.endsWith("999")) {
            return FAIL;
        }
        if (digits.endsWith("888")) {
            return SUCCEED_WITHOUT_RESPONSE;
        }
        if (digits.endsWith("777")) {
            return MAINTENANCE;
        }
        return SUCCEED;
    }
}