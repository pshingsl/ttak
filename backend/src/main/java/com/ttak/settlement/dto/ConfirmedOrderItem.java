package com.ttak.settlement.dto;

import java.time.LocalDateTime;

/**
 * 구매 확정된 주문 상품의 정보. order 기능이 settlement 기능에 넘긴다 (구매 확정 → 정산 항목, T-30).
 * 정산은 이 값만 보고 주문 테이블을 다시 읽지 않는다. 금액은 long (CLAUDE.md: DTO의 금액은 long)
 *
 * @param saleAmount  주문 상품 금액 (단가 × 수량)
 * @param feeRateBps  주문 시점 요율 (POL-05)
 * @param shippingFee 그 판매자별 주문의 배송비. 0이면 배송비 항목을 만들지 않는다
 * @param confirmedAt 규칙상 구매 확정 시각 (구매자 확정이면 지금, 자동 확정이면 auto_confirm_at, POL-09)
 */
public record ConfirmedOrderItem(long sellerId, long sellerOrderId, long orderItemId, long saleAmount,
                                 int feeRateBps, long shippingFee, LocalDateTime confirmedAt) {
}