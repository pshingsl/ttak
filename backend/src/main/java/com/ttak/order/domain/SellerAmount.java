package com.ttak.order.domain;

import com.ttak.common.money.Money;

import java.util.List;

/**
 * 판매자 한 명 몫의 금액 (POL-07). 9-3에서 seller_order.item_amount, shipping_fee가 된다.
 *
 * 규칙
 * - 상품 금액 = 줄마다 (가격 × 수량)의 합
 * - 배송비   = 줄들의 배송비 중 **가장 큰 값 하나**. 한 상자로 묶어 보낸다 (2026-12-09 결정, 9-2)
 *             수량과 관계없다: 지갑 3개를 사도 배송비는 한 번
 *
 * 예: 지갑 10,000원 × 2 (배송비 3,000) + 벨트 5,000원 × 1 (배송비 2,500)
 *     → 상품 금액 25,000, 배송비 3,000, 합계 28,000
 */
public record SellerAmount(Money itemAmount, Money shippingFee) {

    /** 주문할 수 있는 상품이 하나도 없는 판매자 묶음 (장바구니 화면에서 전부 판매 중지된 경우) */
    public static final SellerAmount NONE = new SellerAmount(Money.ZERO, Money.ZERO);

    /**
     * @param lines 같은 판매자의 줄들. 비어 있거나 판매자가 섞이면 우리 코드의 실수라 IllegalArgumentException
     */
    public static SellerAmount of(List<OrderLine> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("주문 줄이 없습니다");
        }
        long sellerId = lines.get(0).sellerId();
        Money itemAmount = Money.ZERO;
        Money shippingFee = Money.ZERO;
        for (OrderLine line : lines) {
            if (line.sellerId() != sellerId) {
                throw new IllegalArgumentException("판매자가 다른 줄이 섞였습니다: " + sellerId + ", " + line.sellerId());
            }
            itemAmount = itemAmount.plus(line.amount());
            shippingFee = shippingFee.max(line.shippingFee());
        }
        return new SellerAmount(itemAmount, shippingFee);
    }

    /** 이 판매자 몫의 결제 금액 = 상품 금액 + 배송비 */
    public Money total() {
        return itemAmount.plus(shippingFee);
    }
}