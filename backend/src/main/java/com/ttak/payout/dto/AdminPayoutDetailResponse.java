package com.ttak.payout.dto;

import com.ttak.settlement.dto.SettlementAccountView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 관리자 지급 상세 (api.md 4.16, FR-PAY-01~03): 목록 한 줄 + 보낸 계좌 + 시도 이력(시도 번호 순서).
 * 계좌는 2차 확정 때 고정한 값이다. 계좌번호는 가린 값만 (POL-37, #12 12-5 결정). V12 전 정산이면 가린 값은 null.
 *
 * [toString을 가리는 이유] 예금주는 개인정보다 (conventions.md 10장)
 */
public record AdminPayoutDetailResponse(long payoutId, long settlementId, long sellerId, String businessName,
                                        long amount, LocalDate payoutDate, String status, LocalDateTime paidAt,
                                        LocalDateTime createdAt, LocalDateTime updatedAt,
                                        String bankCode, String accountNumberMasked, String accountHolder,
                                        List<PayoutAttemptResponse> attempts) {

    public static AdminPayoutDetailResponse of(PayoutRow row, SettlementAccountView account,
                                               List<PayoutAttemptResponse> attempts) {
        return new AdminPayoutDetailResponse(row.payoutId(), row.settlementId(), row.sellerId(), row.businessName(),
                row.amount(), row.payoutDate(), row.status(), row.paidAt(), row.createdAt(), row.updatedAt(),
                account.bankCode(), account.accountNumberMasked(), account.accountHolder(), List.copyOf(attempts));
    }

    @Override
    public String toString() {
        return "AdminPayoutDetailResponse[payoutId=" + payoutId + ", status=" + status + ", 계좌·예금주 가림]";
    }
}