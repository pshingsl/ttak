package com.ttak.order.domain;

/** 결제 상태 (ERD payment.status, state-machines.md 1장). 전이 규칙은 9-5에서 추가 */
public enum PaymentStatus {
    READY,             // 주문서 생성. Toss 결제창으로 가기 전후 (T-01)
    APPROVED,          // Toss 승인 완료 (T-02)
    FAILED,            // Toss가 명확히 실패 (T-03) ■
    PARTIAL_CANCELED,  // 일부 환불 (P2)
    CANCELED           // 전체 취소 (P2) ■
}