package com.ttak.payout.client;

import com.ttak.common.money.Money;
import com.ttak.seller.domain.AccountNumber;

import java.util.Objects;

/**
 * 송금 한 건. 계좌번호는 복호화한 원문이라 AccountNumber로 감싼다 (toString이 가린 값).
 * [toString을 직접 쓴 이유] 예금주도 개인정보라 record 기본 toString(모든 칸을 찍음)을 쓰지 않는다 (conventions.md 10장)
 */
public record BankTransferRequest(String idempotencyKey, String bankCode, AccountNumber accountNumber,
                                  String accountHolder, Money amount) {

    public BankTransferRequest {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(bankCode, "bankCode");
        Objects.requireNonNull(accountNumber, "accountNumber");
        Objects.requireNonNull(accountHolder, "accountHolder");
        if (!Objects.requireNonNull(amount, "amount").isPositive()) {
            throw new IllegalArgumentException("송금 금액은 0보다 커야 합니다: " + idempotencyKey);
        }
    }

    @Override
    public String toString() {
        return "BankTransferRequest[key=" + idempotencyKey + ", bankCode=" + bankCode + ", account=" + accountNumber
                + ", 예금주 가림, amount=" + amount.value() + "]";
    }
}