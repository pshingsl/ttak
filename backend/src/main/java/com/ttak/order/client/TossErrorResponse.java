package com.ttak.order.client;

/** Toss 에러 응답 { "code": "REJECT_CARD_COMPANY", "message": "..." }. message는 읽기만 하고 저장·로그에 쓰지 않는다 */
public record TossErrorResponse(String code, String message) {
}