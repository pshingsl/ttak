package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 판매자 정산 요약 (api.md 4.12, FR-STL-10).
 *  - pendingBalance / outstandingAmount: 아직 정산에 들어가지 않은 항목(PAYABLE) 합계에서 계산 (POL-22, SettlementBalance)
 *  - nextPayoutDate: 지급 대기(READY)·보내는 중(IN_PROGRESS) 지급 중 가장 이른 지급일. 없으면 null (11-3, #12 12-5 결정)
 *  - lastSettlement: 기간 시작이 가장 늦은 정산 (상태 무관). 없으면 null
 */
public record SettlementSummaryResponse(long pendingBalance, long outstandingAmount, LocalDate nextPayoutDate,
                                        LastSettlement lastSettlement) {

    public record LastSettlement(long settlementId, LocalDateTime periodStart, long payoutAmount, String status) {

        public static LastSettlement from(SettlementRow row) {
            return new LastSettlement(row.settlementId(), row.periodStart(), row.payoutAmount(), row.status());
        }
    }
}