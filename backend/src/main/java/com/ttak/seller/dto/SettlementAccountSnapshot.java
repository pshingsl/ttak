package com.ttak.seller.dto;

/**
 * 2차 확정이 정산에 고정할 판매자 계좌 (POL-17). 정산 기능이 판매자 기능에서 받아 간다.
 * 계좌번호는 암호문 그대로 복사한다 (복호화하지 않음. 암호화·복호화는 AccountNumberCipher 한 곳에서만, conventions.md 20장).
 *
 * [toString을 가리는 이유] 예금주는 개인정보이고, 암호문도 로그에 남길 이유가 없다 (conventions.md 10장)
 */
public record SettlementAccountSnapshot(String bankCode, byte[] accountNumberEnc, String accountHolder) {

    @Override
    public String toString() {
        return "SettlementAccountSnapshot[bankCode=" + bankCode + ", 계좌·예금주 가림]";
    }
}