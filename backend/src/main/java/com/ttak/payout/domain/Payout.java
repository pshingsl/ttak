package com.ttak.payout.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/** 지급 (ERD payout). 정산 하나에 지급 하나. 지급 시도(payout_attempt)와 상태 변경은 #12 */
@Getter
public class Payout {

    private Long payoutId;
    private Long settlementId;
    private Long sellerId;
    private Money amount;
    private LocalDate payoutDate;
    private PayoutStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Payout() {
    }

    /**
     * T-50 지급 대기 (2차 확정과 같은 트랜잭션, POL-17). 금액은 0보다 커야 한다 (ck_payout_amount, 0원 이하는 이월 P2)
     */
    public static Payout ready(long settlementId, long sellerId, Money amount, LocalDate payoutDate, LocalDateTime now) {
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("지급 금액은 0보다 커야 합니다: settlementId=" + settlementId);
        }
        Payout payout = new Payout();
        payout.settlementId = settlementId;
        payout.sellerId = sellerId;
        payout.amount = amount;
        payout.payoutDate = Objects.requireNonNull(payoutDate, "payoutDate");
        payout.status = PayoutStatus.READY;
        payout.createdAt = Objects.requireNonNull(now, "now");
        payout.updatedAt = now;
        return payout;
    }
}