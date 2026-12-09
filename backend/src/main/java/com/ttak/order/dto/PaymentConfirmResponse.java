package com.ttak.order.dto;

import com.ttak.order.domain.Payment;

import java.time.LocalDateTime;

/** 결제 승인 결과 (api.md 4.8). 이미 승인된 결제를 다시 요청해도 같은 값이 나간다 (멱등) */
public record PaymentConfirmResponse(long paymentId, String status, LocalDateTime approvedAt, long totalAmount) {

    public static PaymentConfirmResponse from(Payment payment) {
        return new PaymentConfirmResponse(payment.getPaymentId(), payment.getStatus().name(),
                payment.getApprovedAt(), payment.getTotalAmount().value());
    }
}