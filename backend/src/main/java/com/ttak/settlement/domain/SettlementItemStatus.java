package com.ttak.settlement.domain;

/** 정산 항목 상태 (state-machines.md 4장). 만들 때는 항상 PAYABLE (T-30) */
public enum SettlementItemStatus {
    PAYABLE,           // 정산 대기
    REFUND_RESERVED,   // P2 관리자 환불이 예약함 ■
    SETTLED            // 정산에 들어감 (#11 1차 확정, T-31) ■
}