package com.ttak.order.domain;

import com.ttak.common.money.Money;

import java.time.LocalDateTime;

/**
 * PG(Toss)가 알려준 결제 정보. 승인 응답과 단건 조회 응답이 같은 모양이다.
 *
 * [조회 결과를 그대로 믿지 않는다] (POL-39, S-01)
 * "승인 완료"라는 상태만 보고 승인으로 처리하면, 다른 주문의 결제나 금액이 다른 결제를 우리 주문의 승인으로 처리할 수 있다.
 * 주문번호·금액·상태가 모두 맞을 때만 "이 주문의 승인"이다 → isApprovedFor
 *
 * @param approvedAt Toss 응답의 승인 시각을 서울 시각으로 바꾼 값 (서버 시각 아님, POL-25). 승인 전이면 null
 */
public record PgPayment(String paymentKey, String orderNo, PgPaymentStatus status, Money totalAmount,
                        LocalDateTime approvedAt) {

    /** 우리 주문번호·금액과 같은가 */
    public boolean matches(OrderNo expectedOrderNo, Money expectedAmount) {
        return expectedOrderNo.value().equals(orderNo) && expectedAmount.equals(totalAmount);
    }

    /** 이 주문의 승인 완료인가: 승인 상태 + 승인 시각 있음 + 주문번호·금액 일치 */
    public boolean isApprovedFor(OrderNo expectedOrderNo, Money expectedAmount) {
        return status == PgPaymentStatus.APPROVED && approvedAt != null && matches(expectedOrderNo, expectedAmount);
    }

    /** paymentKey는 로그에 남기지 않는다 (conventions.md 8장, 10장) */
    @Override
    public String toString() {
        return "PgPayment[orderNo=" + orderNo + ", status=" + status + ", totalAmount=" + totalAmount.value() + "]";
    }
}