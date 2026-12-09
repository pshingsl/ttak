package com.ttak.order.client;

import lombok.Getter;

/**
 * PG가 확실히 거절함 (예: REJECT_CARD_COMPANY). 결제를 실패로 바꾸고 code를 payment.failure_code에 저장한다.
 * PG의 원본 메시지(카드사 안내 문구 등)는 들고 있지 않는다 (ERD: 코드만 저장).
 */
@Getter
public class PgRejectedException extends RuntimeException {

    private final String code;

    public PgRejectedException(String code, String message) {
        super(message);
        this.code = code;
    }
}