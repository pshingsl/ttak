package com.ttak.mockbank.transfer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 송금 요청 (POST /mock-bank/transfers). 금액은 long(원).
 * [toString을 가리는 이유] 계좌번호·예금주는 로그에 남기지 않는다 (CLAUDE.md). 모의 은행도 같은 규칙
 */
public record TransferRequest(
        @NotBlank @Size(max = 10) String bankCode,
        @NotBlank @Size(max = 30) String accountNumber,
        @NotBlank @Size(max = 50) String accountHolder,
        @Positive long amount) {

    @Override
    public String toString() {
        return "TransferRequest[bankCode=" + bankCode + ", amount=" + amount + ", 계좌·예금주 가림]";
    }
}