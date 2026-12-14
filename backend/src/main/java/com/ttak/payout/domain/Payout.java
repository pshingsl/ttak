package com.ttak.payout.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 지급 (ERD payout, state-machines.md 6장). 정산 하나에 지급 하나.
 * 은행에 실제로 보내는 단위는 지급 시도(PayoutAttempt)이고, 지급의 상태는 시도 결과를 따라간다.
 */
@Getter
public class Payout {

    private Long payoutId;
    private Long settlementId;
    private Long sellerId;
    private Money amount;
    private LocalDate payoutDate;
    private PayoutStatus status;
    private LocalDateTime paidAt;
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

    /** T-51 지급 시작 (첫 시도를 저장할 때). 이미 진행 중이면 그대로 (다음 실행에서 이어서 처리) */
    public void start(LocalDateTime now) {
        if (status == PayoutStatus.IN_PROGRESS) {
            return;
        }
        requireStatus(PayoutStatus.READY, "시작");
        this.status = PayoutStatus.IN_PROGRESS;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    /** T-53 지급 완료. 성공한 시도가 하나 생겼을 때만 부른다 */
    public void markPaid(LocalDateTime paidAt, LocalDateTime now) {
        requireStatus(PayoutStatus.IN_PROGRESS, "완료");
        this.status = PayoutStatus.PAID;
        this.paidAt = Objects.requireNonNull(paidAt, "paidAt");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    /** T-54 관리자 확인 대기 (P1: 명확한 실패 1번, POL-20). 재지급(T-55)은 P2 */
    public void waitForAdmin(LocalDateTime now) {
        requireStatus(PayoutStatus.IN_PROGRESS, "관리자 확인 대기");
        this.status = PayoutStatus.WAITING_ADMIN;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    private void requireStatus(PayoutStatus expected, String what) {
        if (status != expected) {
            throw new IllegalStateException(expected + " 지급만 " + what + "할 수 있습니다: payoutId=" + payoutId
                    + ", status=" + status);
        }
    }
}