package com.ttak.seller.domain;

/**
 * 판매자 상태 (state-machines.md "판매자", ERD seller.status).
 *
 *   (신청) → PENDING → APPROVED ↔ STOPPED → WITHDRAWN
 *              ↓  ↑
 *           REJECTED (다시 신청하면 PENDING, T-73)
 */
public enum SellerStatus {
    PENDING,     // 승인 대기
    APPROVED,    // 승인. 판매자 API를 쓸 수 있다
    REJECTED,    // 반려. 다시 신청할 수 있다
    STOPPED,     // 판매 중지 (P2)
    WITHDRAWN;   // 판매자 탈퇴 (P2)

    /** 다시 신청할 수 있는 상태인지 (FR-SEL-08: 반려된 경우만) */
    public boolean canReapply() {
        return this == REJECTED;
    }
}