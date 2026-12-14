package com.ttak.settlement.dto;

/**
 * 지급에 쓸 고정 계좌 (2차 확정 T-41 때 정산에 복사한 값). 지급 기능이 정산 기능에서 받아 간다.
 * 계좌번호는 암호문 그대로다. 복호화는 지급 서비스가 은행에 보내기 직전에 한다 (POL-37).
 * [toString을 가리는 이유] 예금주는 개인정보다 (conventions.md 10장)
 */
public record SettlementPayoutAccount(String bankCode, byte[] accountNumberEnc, String accountHolder) {

    @Override
    public String toString() {
        return "SettlementPayoutAccount[bankCode=" + bankCode + ", 계좌·예금주 가림]";
    }
}