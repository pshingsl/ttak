package com.ttak.settlement.domain;

/** 정산 상태 (state-machines.md 5장). #11에서는 PENDING(1차), CONFIRMED(2차)만 만든다 */
public enum SettlementStatus {
    PENDING,        // 정산 예정 (1차 확정, T-40). 금액 재계산 가능
    CONFIRMED,      // 정산 확정 (2차 확정, T-41). 금액 고정
    HELD,           // 지급 보류 (P2)
    CARRIED_OVER,   // 0원 이하라 이월 (P2) ■
    PAID            // 지급 완료 (#12, T-44) ■
}