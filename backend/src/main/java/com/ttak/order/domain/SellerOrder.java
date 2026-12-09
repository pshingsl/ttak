package com.ttak.order.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/** 판매자별 주문 (ERD seller_order). 배송과 배송비의 단위 (POL-07). 발송·배송 완료는 #10에서 메서드로 추가 */
@Getter
public class SellerOrder {

    private Long sellerOrderId;
    private Long paymentId;
    private Long sellerId;
    private Money itemAmount;
    private Money shippingFee;
    private SellerOrderStatus status;
    private String courier;
    private String trackingNo;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
    private String deliveredByType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private SellerOrder() {
    }

    /** 주문서 생성. 결제 전 상태로 시작한다 (G-01). 금액은 OrderSheet가 계산한 SellerAmount 그대로 */
    public static SellerOrder pending(long paymentId, long sellerId, SellerAmount amount, LocalDateTime now) {
        Objects.requireNonNull(amount, "amount");
        SellerOrder order = new SellerOrder();
        order.paymentId = paymentId;
        order.sellerId = sellerId;
        order.itemAmount = amount.itemAmount();
        order.shippingFee = amount.shippingFee();
        order.status = SellerOrderStatus.PAYMENT_PENDING;
        order.createdAt = Objects.requireNonNull(now, "now");
        order.updatedAt = now;
        return order;
    }
}