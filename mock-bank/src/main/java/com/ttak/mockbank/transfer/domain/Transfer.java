package com.ttak.mockbank.transfer.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 모의 은행이 받은 송금 하나 (mock_bank.transfer). 계좌번호 전체는 갖지 않는다 (끝 세 자리만 남긴 가린 값).
 */
@Getter
public class Transfer {

    /** 실패 코드 (api.md 3.10) */
    public static final String INVALID_ACCOUNT = "INVALID_ACCOUNT";

    private Long transferId;
    private String idempotencyKey;
    private String bankCode;
    private String accountNumberMasked;
    private long amount;
    private TransferResult result;
    private String responseCode;
    private String bankTransactionId;
    private LocalDateTime createdAt;

    /** MyBatis 전용 */
    private Transfer() {
    }

    public static Transfer succeeded(String idempotencyKey, String bankCode, String accountNumber, long amount,
                                     String bankTransactionId, LocalDateTime now) {
        Transfer transfer = base(idempotencyKey, bankCode, accountNumber, amount, now);
        transfer.result = TransferResult.SUCCEEDED;
        transfer.bankTransactionId = Objects.requireNonNull(bankTransactionId, "bankTransactionId");
        return transfer;
    }

    public static Transfer failed(String idempotencyKey, String bankCode, String accountNumber, long amount,
                                  String responseCode, LocalDateTime now) {
        Transfer transfer = base(idempotencyKey, bankCode, accountNumber, amount, now);
        transfer.result = TransferResult.FAILED;
        transfer.responseCode = Objects.requireNonNull(responseCode, "responseCode");
        return transfer;
    }

    /** 끝 세 자리만 남긴다. 예: 110-123-456999 → ****999 */
    public static String mask(String accountNumber) {
        String digits = accountNumber.replaceAll("[^0-9]", "");
        String last = digits.length() <= 3 ? digits : digits.substring(digits.length() - 3);
        return "****" + last;
    }

    private static Transfer base(String idempotencyKey, String bankCode, String accountNumber, long amount,
                                 LocalDateTime now) {
        if (amount <= 0) {
            throw new IllegalArgumentException("송금 금액은 0보다 커야 합니다");
        }
        Transfer transfer = new Transfer();
        transfer.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        transfer.bankCode = Objects.requireNonNull(bankCode, "bankCode");
        transfer.accountNumberMasked = mask(Objects.requireNonNull(accountNumber, "accountNumber"));
        transfer.amount = amount;
        transfer.createdAt = Objects.requireNonNull(now, "now");
        return transfer;
    }
}