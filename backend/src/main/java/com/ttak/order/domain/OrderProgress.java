package com.ttak.order.domain;

/**
 * 내 주문 목록에 보이는 진행 상태 (FR-ORD-08, api.md 4.8-1, 2026-12-24 결정).
 *
 * 한 주문(결제)에는 판매자별 주문이 여럿 있을 수 있고, 판매자마다 발송·배송 시점이 다르다.
 * 목록에는 **가장 뒤처진 판매자 주문** 기준 하나만 보여준다. 예: A는 배송 완료, B는 발송 전 → "상품 준비 중".
 * 구매자가 "아직 다 안 왔다"를 알아야 하기 때문이다. 판매자별 자세한 상태는 상세(4.8-2)에서 본다.
 *
 * 화면 이름은 프론트가 정한다 (PREPARING = 상품 준비 중 등).
 */
public enum OrderProgress {
    /** 발송 전인 판매자 주문이 있다 (PAID) */
    PREPARING,
    /** 발송 전은 없고, 배송 중인 판매자 주문이 있다 (SHIPPED) */
    SHIPPING,
    /** 모두 배송 완료이고, 구매 확정할 상품이 남았다 */
    DELIVERED,
    /** 모두 배송 완료이고, 확정할 상품이 없다 (구매자 확정 또는 자동 확정이 끝남) */
    CONFIRMED,
    /** 진행 중인 판매자 주문이 없다 (모두 취소, P2 전체 환불). P1에서는 결제된 주문에 생기지 않는다 */
    CANCELED;

    /**
     * @param paidCount        발송 전(PAID) 판매자 주문 수
     * @param shippedCount     배송 중(SHIPPED) 판매자 주문 수
     * @param deliveredCount   배송 완료(DELIVERED) 판매자 주문 수
     * @param confirmableCount 배송 완료된 판매자 주문 안에서 아직 ORDERED인 주문 상품 수 (구매 확정 버튼이 보일 상품)
     */
    public static OrderProgress of(int paidCount, int shippedCount, int deliveredCount, int confirmableCount) {
        if (paidCount < 0 || shippedCount < 0 || deliveredCount < 0 || confirmableCount < 0) {
            throw new IllegalArgumentException("개수는 음수일 수 없습니다: paid=" + paidCount + ", shipped=" + shippedCount
                    + ", delivered=" + deliveredCount + ", confirmable=" + confirmableCount);
        }
        if (confirmableCount > 0 && deliveredCount == 0) {
            // 확정할 상품은 배송 완료된 판매자 주문 안에서만 센다. 배송 완료가 없는데 있으면 집계가 틀린 것
            throw new IllegalArgumentException("배송 완료 없이 확정할 상품이 있습니다: confirmable=" + confirmableCount);
        }
        if (paidCount > 0) {
            return PREPARING;      // 하나라도 발송 전이면 "아직 준비 중" (가장 뒤처진 것 기준)
        }
        if (shippedCount > 0) {
            return SHIPPING;
        }
        if (deliveredCount > 0) {
            return confirmableCount > 0 ? DELIVERED : CONFIRMED;
        }
        return CANCELED;
    }
}