package com.ttak.order.domain;

/**
 * PG(Toss) 쪽 결제 상태를 우리가 판단에 쓰는 세 가지로 줄인 것 (api.md 4.8 4단계의 세 갈래).
 * Toss 상태 이름(DONE 등)은 TossPaymentsClient만 안다. 나중에 PG를 바꿔도 이 세 가지는 그대로다.
 */
public enum PgPaymentStatus {
    APPROVED,  // 승인 완료 (Toss DONE)
    PENDING,   // 아직 승인 전. 승인을 요청하면 된다 (READY, IN_PROGRESS, WAITING_FOR_DEPOSIT)
    CLOSED     // 승인할 수 없음: 취소·만료·중단, 또는 우리가 모르는 상태 (CANCELED, ABORTED, EXPIRED ...)
}