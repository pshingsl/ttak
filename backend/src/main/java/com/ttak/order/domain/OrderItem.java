package com.ttak.order.domain;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 주문 상품 (ERD order_item). 수수료 계산·구매 확정·환불의 단위.
 * 이름·가격·카테고리·요율·판매자를 주문 시점 값으로 복사한다 (POL-05). 정산은 이 행만 본다.
 */
@Getter
public class OrderItem {

    private Long orderItemId;
    private Long sellerOrderId;
    private Long sellerId;
    private Long productId;
    private String productName;
    private Money unitPrice;
    private int quantity;
    private Money amount;
    private Long categoryId;
    private FeeRate feeRate;
    private OrderItemStatus status;
    private LocalDateTime autoConfirmAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime confirmProcessedAt;
    private String confirmType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private OrderItem() {
    }

    /**
     * 주문서의 한 줄을 그 판매자별 주문 아래에 만든다.
     * sellerId는 줄(=상품)의 판매자다. 판매자별 주문의 판매자와 다르면 복합 외래 키가 막는다 (9-1 약점 2)
     */
    public static OrderItem ordered(long sellerOrderId, OrderSheetLine line, LocalDateTime now) {
        OrderItem item = new OrderItem();
        item.sellerOrderId = sellerOrderId;
        item.sellerId = line.sellerId();
        item.productId = line.productId();
        item.productName = line.productName();
        item.unitPrice = line.unitPrice();
        item.quantity = line.quantity();
        item.amount = line.toOrderLine().amount();   // = unitPrice × quantity (ck_order_item_amount)
        item.categoryId = line.categoryId();
        item.feeRate = line.feeRate();
        item.status = OrderItemStatus.ORDERED;
        item.createdAt = Objects.requireNonNull(now, "now");
        item.updatedAt = now;
        return item;
    }
}