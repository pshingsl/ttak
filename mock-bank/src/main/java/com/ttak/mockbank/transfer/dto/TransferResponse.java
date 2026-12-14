package com.ttak.mockbank.transfer.dto;

/**
 * 모의 은행 응답 (api.md 3.10).
 *  - 성공:       { "result": "SUCCEEDED", "bankTransactionId": "MB-..." }
 *  - 실패:       { "result": "FAILED", "code": "INVALID_ACCOUNT" }
 *  - 점검 중:     { "result": "MAINTENANCE" }
 *  - 조회 기록 없음: { "result": "NOT_FOUND" }
 *  - 잘못된 요청:  { "result": "INVALID_REQUEST", "code": "..." }
 * 해당 없는 칸은 null
 */
public record TransferResponse(String result, String bankTransactionId, String code) {

    public static TransferResponse succeeded(String bankTransactionId) {
        return new TransferResponse("SUCCEEDED", bankTransactionId, null);
    }

    public static TransferResponse failed(String code) {
        return new TransferResponse("FAILED", null, code);
    }

    public static TransferResponse maintenance() {
        return new TransferResponse("MAINTENANCE", null, null);
    }

    public static TransferResponse notFound() {
        return new TransferResponse("NOT_FOUND", null, null);
    }

    public static TransferResponse invalidRequest(String code) {
        return new TransferResponse("INVALID_REQUEST", null, code);
    }
}