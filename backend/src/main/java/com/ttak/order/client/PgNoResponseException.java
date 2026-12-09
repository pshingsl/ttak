package com.ttak.order.client;

/**
 * PG 호출의 결과를 모름 (POL-39). 승인됐을 수도, 안 됐을 수도 있다.
 * 결제를 실패로 바꾸지 않고 대기(READY)로 둔다. 다시 요청이 오면 조회로 확인한다.
 *
 * 메시지에는 주문번호만 넣는다. paymentKey, Toss 원본 메시지, 원인 예외는 넣지 않는다:
 * 원인 예외(ResourceAccessException)의 메시지에는 조회 URL이 들어 있고, 그 URL에 paymentKey가 있다.
 */
public class PgNoResponseException extends RuntimeException {

    public PgNoResponseException(String message) {
        super(message);
    }
}