package com.ttak.order.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 결제 1건 (ERD payment). 9-3은 만들기만 한다. 승인·실패는 9-5에서 메서드로 추가한다 (setter 없음).
 * 배송지 칸은 개인정보다. 이 객체를 통째로 로그에 남기지 않는다 (Lombok @ToString을 붙이지 않음).
 */
@Getter
public class Payment {

    private Long paymentId;
    private String orderNo;
    private Long memberId;
    private Money totalAmount;
    private String receiverName;
    private String receiverPhone;
    private String zipCode;
    private String address;
    private String addressDetail;
    private String pgPaymentKey;
    private PaymentStatus status;
    private LocalDateTime approvedAt;
    private String failureCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Payment() {
    }

    /** 주문서 생성 (T-01). 결제 대기 상태로 시작한다 */
    public static Payment ready(OrderNo orderNo, long memberId, Money totalAmount, ShippingAddress shippingAddress,
                                LocalDateTime now) {
        Objects.requireNonNull(totalAmount, "totalAmount");
        if (!totalAmount.isPositive()) {
            // 상품 가격이 100원 이상이라 생길 수 없다. 생기면 계산 실수 (ck_payment_total_amount도 막음)
            throw new IllegalArgumentException("결제 금액은 0보다 커야 합니다");
        }
        Payment payment = new Payment();
        payment.orderNo = orderNo.value();
        payment.memberId = memberId;
        payment.totalAmount = totalAmount;
        payment.receiverName = shippingAddress.receiverName();
        payment.receiverPhone = shippingAddress.receiverPhone();
        payment.zipCode = shippingAddress.zipCode();
        payment.address = shippingAddress.address();
        payment.addressDetail = shippingAddress.addressDetail();
        payment.status = PaymentStatus.READY;
        payment.createdAt = Objects.requireNonNull(now, "now");
        payment.updatedAt = now;
        return payment;
    }
}