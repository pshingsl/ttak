package com.ttak.order.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 판매자 주문 목록의 한 건 (api.md 4.9-1). 판매자 주문 화면(UI-S-03) 하나에서 발송까지 하도록
 * 주문 상품과 배송지를 함께 준다 (10-1 결정: 상세 API를 따로 두지 않음).
 *
 * shippingAddress: 결제 완료·발송 상태에서만 값이 있고, 배송 완료·취소면 null (10-1 결정)
 */
public record SellerOrderSummaryResponse(
        long sellerOrderId,
        String orderNo,
        String status,
        long itemAmount,
        long shippingFee,
        LocalDateTime paidAt,
        String courier,
        String trackingNo,
        LocalDateTime shippedAt,
        LocalDateTime deliveredAt,
        ShippingAddressResponse shippingAddress,
        List<Item> items
) {

    /** 구매자가 입력한 배송지. 판매자에게 보여주되, 로그에 남지 않게 toString은 가린다 */
    public record ShippingAddressResponse(String receiver, String phone, String zipCode, String address,
                                          String addressDetail) {
        @Override
        public String toString() {
            return "ShippingAddressResponse[개인정보 가림]";
        }
    }

    /**
     * 주문 상품. 이름·가격은 주문 시점 값 (POL-05).
     * 요율은 넣지 않았다: 판매자는 정산 상세(#11, api.md 4.14)에서 항목별 요율을 본다
     */
    public record Item(long orderItemId, long productId, String productName, long unitPrice, int quantity,
                       long amount, String status, LocalDateTime confirmedAt) {
    }
}