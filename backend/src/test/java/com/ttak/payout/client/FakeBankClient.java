package com.ttak.payout.client;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.Map;

/**
 * 통합 테스트용 가짜 은행. 모의 은행(api.md 3.10)과 같은 끝자리 규칙으로, 네트워크 없이 답한다.
 *   999 → FAILED(INVALID_ACCOUNT), 기록함
 *   888 → 성공으로 기록하고 UNKNOWN을 돌려줌 (응답이 안 온 상황)
 *   777 → DEFERRED(MAINTENANCE), 기록 안 함
 *   그 외 → SUCCEEDED, 기록함
 *   같은 키로 다시 보내면 기록된 결과 그대로. 조회는 기록이 없으면 FAILED(NOT_FOUND)
 *
 * 장애 흉내 (#12 12-6, 중복 송금 시나리오):
 *   crashAfterNextTransfer() → 다음 송금을 은행은 규칙대로 처리(기록)하고, 앱 쪽에는 예외를 던진다 (은행 호출 직후 앱이 멈춘 상황)
 *   lookUpUnknownTimes(n)    → 다음 n번의 조회는 결과를 모름(UNKNOWN) (조회 중 은행 장애)
 *
 * 사용법: @Autowired FakeBankClient bank; @BeforeEach에서 bank.reset() (모든 통합 테스트가 이 객체 하나를 같이 씀)
 * 은행을 트랜잭션 안에서 부르면 calledInsideTransaction()이 true가 된다 (POL-30 확인용)
 */
public class FakeBankClient implements BankClient {

    private final Map<String, BankResult> recorded = new HashMap<>();
    private final Map<String, Integer> transferCalls = new HashMap<>();
    private int lookUpCount;
    private int seq;
    private boolean calledInsideTransaction;
    private boolean crashAfterNextTransfer;
    private int unknownLookUpsLeft;

    public synchronized void reset() {
        recorded.clear();
        transferCalls.clear();
        lookUpCount = 0;
        calledInsideTransaction = false;
        crashAfterNextTransfer = false;
        unknownLookUpsLeft = 0;
    }

    @Override
    public synchronized BankResult transfer(BankTransferRequest request) {
        BankResult result = handleTransfer(request);
        if (crashAfterNextTransfer) {
            crashAfterNextTransfer = false;
            throw new IllegalStateException("가짜 장애: 은행은 처리했지만 앱이 결과를 받기 전에 멈춤");
        }
        return result;
    }

    private BankResult handleTransfer(BankTransferRequest request) {
        checkTransaction();
        String key = request.idempotencyKey();
        transferCalls.merge(key, 1, Integer::sum);
        if (recorded.containsKey(key)) {
            return recorded.get(key);
        }
        String account = request.accountNumber().value();
        if (account.endsWith("999")) {
            return record(key, BankResult.failed("INVALID_ACCOUNT"));
        }
        if (account.endsWith("888")) {
            record(key, BankResult.succeeded("FAKE-" + (++seq)));
            return BankResult.unknown();
        }
        if (account.endsWith("777")) {
            return BankResult.deferred(BankResult.MAINTENANCE);
        }
        return record(key, BankResult.succeeded("FAKE-" + (++seq)));
    }

    @Override
    public synchronized BankResult lookUp(String idempotencyKey) {
        checkTransaction();
        lookUpCount++;
        if (unknownLookUpsLeft > 0) {
            unknownLookUpsLeft--;
            return BankResult.unknown();
        }
        return recorded.getOrDefault(idempotencyKey, BankResult.failed(BankResult.NOT_FOUND));
    }

    /** 장애 흉내: 다음 송금은 은행이 처리(기록)하지만 앱에는 예외 (은행 호출 직후 앱이 멈춘 상황) */
    public synchronized void crashAfterNextTransfer() {
        crashAfterNextTransfer = true;
    }

    /** 장애 흉내: 다음 times번의 조회는 결과를 모름 (조회 중 은행 장애) */
    public synchronized void lookUpUnknownTimes(int times) {
        unknownLookUpsLeft = times;
    }

    /** 테스트 준비: 이 키의 송금을 은행이 이미 성공으로 기록해 둔 상태 (앱이 호출 중에 죽은 경우 등) */
    public synchronized void givenRecordedSuccess(String idempotencyKey) {
        record(idempotencyKey, BankResult.succeeded("FAKE-" + (++seq)));
    }

    public synchronized int transferCount(String idempotencyKey) {
        return transferCalls.getOrDefault(idempotencyKey, 0);
    }

    public synchronized int totalTransferCount() {
        return transferCalls.values().stream().mapToInt(Integer::intValue).sum();
    }

    public synchronized int lookUpCount() {
        return lookUpCount;
    }

    public synchronized boolean calledInsideTransaction() {
        return calledInsideTransaction;
    }

    private BankResult record(String key, BankResult result) {
        recorded.put(key, result);
        return result;
    }

    private void checkTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            calledInsideTransaction = true;
        }
    }
}