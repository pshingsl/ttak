package com.ttak.order.dto;

/**
 * 장바구니 한 줄.
 * @param price       상품의 "지금" 가격 (담을 때 가격이 아님)
 * @param amount      price × quantity
 * @param shippingFee 이 상품의 배송비 (판매자 묶음의 배송비는 CartSellerGroupResponse)
 * @param orderable   false면 판매 중지·삭제됐거나 판매자가 승인 상태가 아님. 화면은 "구매 불가"로 보여주고 합계에서 뺀다
 */
public record CartLineResponse(
        long cartItemId,
        long productId,
        String name,
        long price,
        int quantity,
        long amount,
        long shippingFee,
        String mainImageUrl,
        boolean orderable
) {
}