package com.ttak.order.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 장바구니 한 줄 (ERD cart_item). 가격은 들고 있지 않다: 주문 때 상품의 지금 가격으로 다시 계산한다 (FR-ORD-04).
 *
 * [수량 상수를 public으로 둔 이유]
 * 요청 DTO의 @Min, @Max와 수량 증가 SQL의 상한이 이 상수를 본다. DB(ck_cart_item_quantity)는 V7에 숫자로 적혀 있다.
 * Product.MIN_PRICE와 같은 방식이다.
 */
@Getter
public class CartItem {

    public static final int MIN_QUANTITY = 1;
    public static final int MAX_QUANTITY = 99;   // E-01, conventions.md 9장

    /** 합친 수량이 상한을 넘을 때 fields의 reason. 상수로 만들어 사용자가 보낸 값이 섞이지 않게 한다 */
    public static final String QUANTITY_EXCEEDED_REASON = "장바구니 수량은 상품마다 최대 " + MAX_QUANTITY + "개입니다";

    private Long cartItemId;
    private Long memberId;
    private Long productId;
    private int quantity;
    private LocalDateTime createdAt;

    /** MyBatis 전용 */
    private CartItem() {
    }

    /** 처음 담기. 같은 상품이 이미 있으면 이걸 쓰지 않고 수량을 더한다 (CartService) */
    public static CartItem create(long memberId, long productId, int quantity, LocalDateTime now) {
        requireQuantity(quantity);
        CartItem item = new CartItem();
        item.memberId = memberId;
        item.productId = productId;
        item.quantity = quantity;
        item.createdAt = Objects.requireNonNull(now, "now");
        return item;
    }

    /** 요청 DTO가 먼저 막으므로, 여기 오면 우리 코드의 실수다 → IllegalArgumentException(500) */
    private static void requireQuantity(int quantity) {
        if (quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity는 " + MIN_QUANTITY + "~" + MAX_QUANTITY + " 사이여야 합니다");
        }
    }
}