package com.ttak.order.domain;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;

import java.util.Objects;

/**
 * 주문서 한 줄: 주문 "시점"에 복사해 둘 값 전부 (POL-05). 그대로 order_item 한 행이 된다.
 *
 * @param unitPrice   주문 시점 가격 (장바구니에 담을 때 가격이 아님, FR-ORD-04)
 * @param shippingFee 이 상품의 배송비. 판매자별 배송비는 SellerAmount가 정한다 (POL-07)
 * @param feeRate     주문 시점 카테고리 요율 (POL-05)
 */
public record OrderSheetLine(long productId, long sellerId, String sellerName, String productName, long categoryId,
                             Money unitPrice, Money shippingFee, int quantity, FeeRate feeRate) {

    public OrderSheetLine {
        Objects.requireNonNull(productName, "productName");
        Objects.requireNonNull(feeRate, "feeRate");
        toLine(productId, sellerId, unitPrice, quantity, shippingFee);   // 금액·수량 검사는 OrderLine에 맡긴다
    }

    public OrderLine toOrderLine() {
        return toLine(productId, sellerId, unitPrice, quantity, shippingFee);
    }

    private static OrderLine toLine(long productId, long sellerId, Money unitPrice, int quantity, Money shippingFee) {
        return new OrderLine(productId, sellerId, unitPrice, quantity, shippingFee);
    }
}