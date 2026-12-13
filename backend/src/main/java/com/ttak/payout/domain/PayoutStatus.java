package com.ttak.payout.domain;

/** 지급 상태 (state-machines.md 6장). #11에서는 READY만 만든다. 나머지는 #12 지급 배치 */
public enum PayoutStatus {
    READY,          // 지급 대기 (2차 확정이 만듦, T-50)
    IN_PROGRESS,    // 은행에 보내는 중 (#12)
    PAID,           // 지급 완료 (#12)
    WAITING_ADMIN,  // 관리자 확인 필요 (#12)
    DELAYED,        // P3
    RETURNED        // P3 ■
}