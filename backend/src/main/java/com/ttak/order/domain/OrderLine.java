package com.ttak.order.domain;

import com.ttak.common.money.Money;

import java.util.Objects;

/**
 * 주문할 상품 한 줄의 금액 재료. 장바구니 합계(9-2)와 주문 생성(9-3)이 같은 계산을 쓰게 한다.
 *
 * @param unitPrice   상품의 "지금" 가격 (장바구니는 가격을 저장하지 않는다)
 * @param shippingFee 이 상품의 배송비. 판매자별 배송비는 SellerAmount가 정한다 (POL-07)
 */
public record OrderLine(long productId, long sellerId, Money unitPrice, int quantity, Money shippingFee) {

    public OrderLine {
        Objects.requireNonNull(unitPrice, "unitPrice");
        Objects.requireNonNull(shippingFee, "shippingFee");
        if (quantity < CartItem.MIN_QUANTITY || quantity > CartItem.MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity 범위 밖: " + quantity);
        }
    }

    /** 상품 금액 = 가격 × 수량 (ck_order_item_amount와 같은 식). 넘치면 예외 (Money.times → multiplyExact) */
    public Money amount() {
        return unitPrice.times(quantity);
    }
}