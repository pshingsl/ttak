package com.ttak.payout.client;

/**
 * 은행 호출 (POL-19, POL-20). 실제 구현은 MockBankClient(모의 은행 HTTP), 통합 테스트는 가짜로 바꿔 끼운다 (12-3).
 * 은행 쪽 결과는 예외가 아니라 BankResult로 돌려준다: 호출하는 쪽이 네 가지를 빠짐없이 처리하게.
 *
 * 반드시 트랜잭션 밖에서 부른다 (POL-30). 시도를 저장·커밋한 뒤에 부른다 (conventions.md 17장).
 */
public interface BankClient {

    /** 송금. 같은 멱등 키로 다시 보내면 은행이 처음 결과를 돌려준다 */
    BankResult transfer(BankTransferRequest request);

    /**
     * 결과 조회 (POL-20: 응답 없음·멈춘 요청 뒤). 은행에 기록이 없으면 FAILED(NOT_FOUND).
     * 조회가 안 되면(시간 초과, 연결 실패, 5xx) UNKNOWN: 시도는 그대로 두고 다음 실행에서 다시 조회한다.
     * 조회는 새 송금이 아니라서 DEFERRED를 돌려주지 않는다
     */
    BankResult lookUp(String idempotencyKey);
}