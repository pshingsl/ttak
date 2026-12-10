package com.ttak.order.dto;

import java.time.LocalDateTime;

/**
 * 판매자 주문 목록의 한 줄 (SellerOrderMapper.xml sellerOrderSummaryRowMap). 판매자별 주문 + 결제의 주문번호·배송지.
 *
 * 배송지는 SQL에서 항상 읽고, 보여줄지는 서비스가 SellerOrderStatus.revealsShippingAddress()로 정한다.
 * (규칙을 SQL의 CASE에 두지 않고 domain에 둔다. CLAUDE.md "규칙은 domain 안에")
 *
 * [toString을 가리는 이유] 배송지는 개인정보다. record 기본 toString은 모든 값을 찍어서,
 * 누가 log.debug("{}", row)를 쓰면 이름·전화번호·주소가 로그에 남는다 (conventions.md 10장)
 */
public record SellerOrderSummaryRow(long sellerOrderId, String orderNo, String status, long itemAmount,
                                    long shippingFee, LocalDateTime paidAt,
                                    String courier, String trackingNo,
                                    LocalDateTime shippedAt, LocalDateTime deliveredAt,
                                    String receiverName, String receiverPhone, String zipCode,
                                    String address, String addressDetail) {

    @Override
    public String toString() {
        return "SellerOrderSummaryRow[sellerOrderId=" + sellerOrderId + ", status=" + status + ", 배송지 가림]";
    }
}