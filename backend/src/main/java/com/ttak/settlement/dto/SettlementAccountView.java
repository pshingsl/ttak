package com.ttak.settlement.dto;

/**
 * 화면에 보여줄 정산의 고정 계좌 (2차 확정 T-41 때 복사한 값). 관리자 지급 상세가 정산 기능에서 받아 간다 (#12 12-5).
 * 암호문은 담지 않는다. 계좌번호는 가린 값만 (POL-37: 화면 때문에 복호화하지 않음).
 * accountNumberMasked는 V12 전에 2차 확정된 정산이면 null.
 *
 * [toString을 가리는 이유] 예금주는 개인정보다 (conventions.md 10장)
 */
public record SettlementAccountView(String bankCode, String accountNumberMasked, String accountHolder) {

    @Override
    public String toString() {
        return "SettlementAccountView[bankCode=" + bankCode + ", 계좌·예금주 가림]";
    }
}