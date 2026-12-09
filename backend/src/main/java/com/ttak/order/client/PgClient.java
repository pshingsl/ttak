package com.ttak.order.client;

import com.ttak.common.money.Money;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.PgPayment;

import java.util.Optional;

/**
 * 결제대행사(PG) 호출. 실제 구현은 TossPaymentsClient, 통합 테스트는 FakePgClient (conventions.md 16장 test 프로필).
 *
 * [인터페이스로 둔 이유]
 * 1. 통합 테스트가 진짜 Toss를 부르지 않게 가짜로 바꿔 끼운다
 * 2. 9-5 서비스는 "승인됨 / 거절됨 / 모름" 세 결과만 알면 된다. HTTP 상태 코드나 Toss 에러 코드 표는 구현 안에 둔다
 *
 * 반드시 트랜잭션 밖에서 부른다 (POL-30). 응답을 기다리는 동안 DB 커넥션을 잡고 있지 않게.
 */
public interface PgClient {

    /**
     * 결제 승인.
     * @throws PgRejectedException   PG가 확실히 거절함 (카드 한도 초과 등). 결제를 실패로 바꿔도 된다
     * @throws PgNoResponseException 결과를 모름 (시간 초과, 연결 실패, PG 내부 오류). 결제를 실패로 바꾸면 안 된다 (POL-39)
     */
    PgPayment confirm(String paymentKey, OrderNo orderNo, Money amount);

    /**
     * 결제 단건 조회 (POL-39: 응답 없음 뒤 다시 요청이 오면 먼저 확인).
     * @return PG에 그 결제가 없으면 빈 값
     * @throws PgRejectedException, PgNoResponseException confirm과 같은 기준
     */
    Optional<PgPayment> findPayment(String paymentKey);
}