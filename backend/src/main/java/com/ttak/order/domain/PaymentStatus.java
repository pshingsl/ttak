package com.ttak.order.domain;

import java.util.Arrays;
import java.util.List;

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

    /**
     * 결제된 상태인가 (9-6 결정, api.md 4.8-1). 구매자의 "내 주문"에는 이 상태 + 결과 모름(READY + 키)이 보인다:
     * 그 규칙은 키도 봐야 해서 Payment.isVisibleToBuyer()에 있다 (2026-12-25 결정).
     * 한 번이라도 결제된 것만 주문이다. READY(결제창을 닫음)와 FAILED(거절)는 주문이 아니라 "결제 시도"다.
     * 기록은 DB에 남는다 (대사, 고객 문의, P3 정리 배치)
     */
    public boolean isVisibleToBuyer() {
        return this == APPROVED || this == PARTIAL_CANCELED || this == CANCELED;
    }

    /** SQL의 IN 조건에 넣을 목록. 규칙은 위 메서드 하나에 두고 SQL은 결과만 쓴다 */
    public static List<PaymentStatus> visibleToBuyer() {
        return Arrays.stream(values()).filter(PaymentStatus::isVisibleToBuyer).toList();
    }
}
