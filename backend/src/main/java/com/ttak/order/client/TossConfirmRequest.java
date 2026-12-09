package com.ttak.order.client;

/** Toss 결제 승인 요청 본문 (POST /v1/payments/confirm). 이름은 Toss가 정한 JSON 이름 그대로 */
public record TossConfirmRequest(String paymentKey, String orderId, long amount) {

    @Override
    public String toString() {
        return "TossConfirmRequest[orderId=" + orderId + ", amount=" + amount + "]";   // paymentKey 가림
    }
}