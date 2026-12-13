package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 정산 조회의 한 줄 (SettlementMapper.xml settlementRowMap). 정산 + 판매자 상호.
 * 판매자 화면과 관리자 화면이 같이 쓰고, 무엇을 내보낼지는 응답 DTO가 정한다 (판매자 응답에는 계좌·상호 없음).
 * 계좌번호 암호문은 읽지 않는다 (화면에 보여주지 않음, 11-3 결정).
 *
 * [toString을 가리는 이유] 예금주는 개인정보다 (conventions.md 10장)
 */
public record SettlementRow(long settlementId, long sellerId, String businessName,
                            LocalDateTime periodStart, LocalDateTime periodEnd, String status,
                            long totalSaleAmount, long totalFeeAmount, long totalFeeVatAmount,
                            long totalAdjustmentAmount, long carryOverAmount, long payoutAmount,
                            LocalDate payoutDate, String bankCode, String accountHolder,
                            LocalDateTime firstConfirmedAt, LocalDateTime secondConfirmedAt) {

    @Override
    public String toString() {
        return "SettlementRow[settlementId=" + settlementId + ", sellerId=" + sellerId + ", status=" + status
                + ", 예금주 가림]";
    }
}