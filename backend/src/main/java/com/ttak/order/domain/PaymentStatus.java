package com.ttak.order.domain;

/**
 * 결제 상태 (ERD payment.status, state-machines.md 1장).
 * 허용된 다음 상태는 이 Enum이 안다 (state-machines.md 구현 규칙 3). 표에 없는 전이는 허용하지 않는다.
 */
public enum PaymentStatus {
    READY,             // 주문서 생성. Toss 결제창으로 가기 전후 (T-01)
    APPROVED,          // Toss 승인 완료 (T-02)
    FAILED,            // Toss가 명확히 실패 (T-03) ■
    PARTIAL_CANCELED,  // 일부 환불 (P2)
    CANCELED;          // 전체 취소 (P2) ■

    public boolean canChangeTo(PaymentStatus next) {
        return switch (this) {
            case READY -> next == APPROVED || next == FAILED;                     // T-02, T-03
            case APPROVED -> next == PARTIAL_CANCELED || next == CANCELED;        // T-04, T-05 (P2)
            case PARTIAL_CANCELED -> next == CANCELED;                            // T-05 (P2)
            case FAILED, CANCELED -> false;                                       // 최종 상태
        };
    }
}