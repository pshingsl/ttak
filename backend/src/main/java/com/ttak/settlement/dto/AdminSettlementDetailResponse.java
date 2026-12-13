package com.ttak.settlement.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 관리자 정산 상세 (api.md 4.16): 판매자 상세(4.14) + 판매자 ID·상호 + 확정 시각 + 고정된 계좌의 은행 코드·예금주.
 * 계좌번호는 보여주지 않는다 (11-3 결정: 복호화하지 않음. 가린 계좌번호는 #12 지급 상세에서).
 * 2차 확정 전(PENDING)이면 bankCode·accountHolder·secondConfirmedAt은 null.
 *
 * [toString을 가리는 이유] 예금주는 개인정보다 (conventions.md 10장)
 */
public record AdminSettlementDetailResponse(long settlementId, long sellerId, String businessName,
                                            LocalDateTime periodStart, LocalDateTime periodEnd,
                                            long totalSaleAmount, long totalFeeAmount, long totalFeeVatAmount,
                                            long totalAdjustmentAmount, long carryOverAmount, long payoutAmount,
                                            LocalDate payoutDate, String status,
                                            String bankCode, String accountHolder,
                                            LocalDateTime firstConfirmedAt, LocalDateTime secondConfirmedAt,
                                            List<SettlementItemResponse> items) {

    public static AdminSettlementDetailResponse of(SettlementRow row, List<SettlementItemRow> items) {
        return new AdminSettlementDetailResponse(row.settlementId(), row.sellerId(), row.businessName(),
                row.periodStart(), row.periodEnd(),
                row.totalSaleAmount(), row.totalFeeAmount(), row.totalFeeVatAmount(),
                row.totalAdjustmentAmount(), row.carryOverAmount(), row.payoutAmount(),
                row.payoutDate(), row.status(), row.bankCode(), row.accountHolder(),
                row.firstConfirmedAt(), row.secondConfirmedAt(),
                items.stream().map(SettlementItemResponse::from).toList());
    }

    @Override
    public String toString() {
        return "AdminSettlementDetailResponse[settlementId=" + settlementId + ", status=" + status + ", 예금주 가림]";
    }
}