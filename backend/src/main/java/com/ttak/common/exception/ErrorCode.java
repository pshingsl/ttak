package com.ttak.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 에러 코드 목록 (api.md 5장, conventions.md 8장).
 * 응답의 error.code에는 이 Enum의 이름이 그대로 나간다.
 * 상태는 Spring의 HttpStatus 대신 int로 둔다. 도메인이 이 Enum을 쓰기 때문이다(conventions.md 1장).
 * 기능별 코드는 그 기능을 만들 때 api.md 5장에서 옮겨 온다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통
    INVALID_INPUT(400, "입력값이 올바르지 않습니다"),
    IMAGE_TOO_LARGE(400, "이미지 파일이 너무 큽니다"),
    IMAGE_TYPE_NOT_ALLOWED(400, "JPEG, PNG, WebP 이미지만 올릴 수 있습니다"),
    FEE_RATE_INVALID(400, "수수료율이 허용 범위를 벗어났습니다"),
    UNAUTHORIZED(401, "로그인이 필요합니다"),
    REFRESH_TOKEN_INVALID(401, "다시 로그인해 주세요"),
    INVALID_CREDENTIALS(401, "아이디 또는 비밀번호가 올바르지 않습니다"),
    MEMBER_WITHDRAWN(401, "탈퇴한 회원입니다"),
    FORBIDDEN(403, "권한이 없습니다"),
    SELLER_NOT_APPROVED(403, "승인된 판매자만 이용할 수 있습니다"),
    NOT_FOUND(404, "요청한 주소를 찾을 수 없습니다"),
    SELLER_NOT_FOUND(404, "판매자 정보를 찾을 수 없습니다"),
    SELLER_ACCOUNT_NOT_FOUND(404, "정산 계좌가 등록되어 있지 않습니다"),
    CATEGORY_NOT_FOUND(404, "카테고리를 찾을 수 없습니다"),
    IMAGE_NOT_FOUND(404, "이미지를 찾을 수 없습니다"),
    PRODUCT_NOT_FOUND(404, "상품을 찾을 수 없습니다"),
    PAYMENT_NOT_FOUND(404, "결제를 찾을 수 없습니다"),
    CART_ITEM_NOT_FOUND(404, "장바구니에서 상품을 찾을 수 없습니다"),
    SELLER_ORDER_NOT_FOUND(404, "주문을 찾을 수 없습니다"),
    ORDER_ITEM_NOT_FOUND(404, "주문 상품을 찾을 수 없습니다"),
    SETTLEMENT_NOT_FOUND(404, "정산을 찾을 수 없습니다"),
    PAYOUT_NOT_FOUND(404, "지급을 찾을 수 없습니다"),
    METHOD_NOT_ALLOWED(405, "지원하지 않는 요청 방식입니다"),
    LOGIN_ID_DUPLICATED(409, "이미 사용 중인 아이디입니다"),
    SELLER_ALREADY_APPLIED(409, "이미 판매자 신청을 했습니다"),
    BUSINESS_NUMBER_DUPLICATED(409, "이미 다른 판매자가 사용 중인 사업자번호입니다"),
    SELLER_NOT_PENDING(409, "승인 대기 중인 신청이 아닙니다"),
    SELF_PURCHASE_NOT_ALLOWED(409, "자기 상품은 구매할 수 없습니다"),
    PRODUCT_NOT_ON_SALE(409, "판매 중이 아닌 상품이 들어 있습니다"),
    PAYMENT_AMOUNT_MISMATCH(409, "결제 금액이 주문 금액과 다릅니다"),
    PAYMENT_ALREADY_FAILED(409, "승인되지 않은 결제입니다. 다시 주문해 주세요"),
    PAYMENT_KEY_MISMATCH(409, "이미 다른 결제로 승인을 요청한 주문입니다"),
    PAYMENT_NOT_CHECKABLE(409, "확인할 결제가 없습니다. 결제가 진행되지 않은 주문이라 다시 주문해 주세요"),
    SELLER_ORDER_NOT_PAID(409, "결제 완료 상태의 주문만 발송할 수 있습니다"),
    SELLER_ORDER_NOT_SHIPPED(409, "발송된 주문만 배송 완료 처리할 수 있습니다"),
    DELIVERY_TOO_EARLY(409, "발송 후 정해진 시간이 지나야 배송 완료 처리를 할 수 있습니다"),
    ORDER_ITEM_NOT_DELIVERED(409, "배송 완료된 상품만 구매 확정할 수 있습니다"),
    ORDER_ITEM_REFUND_IN_PROGRESS(409, "환불 처리 중인 상품입니다"),
    DEMO_PRODUCT_LIMIT(409, "데모 판매자는 상품을 더 등록할 수 없습니다"),
    DEMO_PRODUCT_PROTECTED(409, "데모 기본 상품은 삭제하거나 판매 중지할 수 없습니다"),
    FEE_RATE_START_IN_PAST(409, "수수료율 적용 시작은 지금 이후여야 합니다"),
    FEE_RATE_LARGE_CHANGE(409, "직전 요율과 차이가 커서 한 번 더 확인이 필요합니다"),
    FEE_RATE_START_DUPLICATED(409, "같은 시작 시각의 요율이 이미 있습니다"),
    SETTLEMENT_NOT_PAYABLE(409, "지급할 금액이 없는 정산입니다"),
    TOO_MANY_LOGIN_ATTEMPTS(429, "로그인 실패가 많아 잠시 막혔습니다. 잠시 후 다시 시도해 주세요"),
    TOO_MANY_REQUESTS(429, "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요"),
    INTERNAL_ERROR(500, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요"),
    PG_APPROVAL_FAILED(502, "결제가 승인되지 않았습니다"),
    PG_TIMEOUT(502, "결제를 확인하고 있습니다. 잠시 후 다시 시도해 주세요");

    private final int status;
    private final String message;
}
