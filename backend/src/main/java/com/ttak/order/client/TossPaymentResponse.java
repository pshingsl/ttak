package com.ttak.order.client;

/**
 * Toss 결제 응답에서 우리가 쓰는 칸만 (승인 응답, 단건 조회 응답 공통).
 * Toss는 칸을 훨씬 많이 보내지만(method, card ...), 모르는 칸은 무시하고 읽는다 (Jackson 3 기본값).
 *
 * @param totalAmount Long: 칸이 없으면 null이라 "본문이 이상함"을 알아챌 수 있다 (long이면 조용히 0)
 * @param approvedAt  ISO 8601 + 시간대 (예: 2026-12-07T10:00:05+09:00). 승인 전이면 null
 */
public record TossPaymentResponse(String paymentKey, String orderId, String status, Long totalAmount,
                                  String approvedAt) {

    @Override
    public String toString() {
        return "TossPaymentResponse[orderId=" + orderId + ", status=" + status + "]";
    }
}