package com.ttak.order.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 주문 상세 (api.md 4.8-2). 결제 → 판매자별 주문 → 주문 상품 (POL-01 구조 그대로).
 * 주문 상품의 orderItemId와 status는 구매 확정 버튼(#11)이 쓴다.
 */
public record OrderDetailResponse(
        long paymentId,
        String orderNo,
        String orderName,
        String status,
        long totalAmount,
        LocalDateTime orderedAt,
        LocalDateTime approvedAt,
        ShippingAddressResponse shippingAddress,
        List<SellerOrderDetail> sellerOrders
) {

    /** 본인이 입력한 배송지. 본인에게만 보여서 가리지 않는다. 로그에 남기지 않게 toString은 가린다 */
    public record ShippingAddressResponse(String receiver, String phone, String zipCode, String address,
                                          String addressDetail) {
        @Override
        public String toString() {
            return "ShippingAddressResponse[개인정보 가림]";
        }
    }

    public record SellerOrderDetail(long sellerOrderId, String sellerName, String status, long itemAmount,
                                    long shippingFee, String courier, String trackingNo,
                                    LocalDateTime shippedAt, LocalDateTime deliveredAt,
                                    List<OrderItemDetail> items) {
    }

    public record OrderItemDetail(long orderItemId, long productId, String productName, long unitPrice,
                                  int quantity, long amount, String status,
                                  LocalDateTime autoConfirmAt, LocalDateTime confirmedAt) {
    }
}