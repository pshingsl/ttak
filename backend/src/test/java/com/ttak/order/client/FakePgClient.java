package com.ttak.order.client;

import com.ttak.common.money.Money;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.PgPayment;
import com.ttak.order.domain.PgPaymentStatus;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 통합 테스트용 가짜 PG. 진짜 Toss를 부르지 않고, 테스트가 정한 결과를 돌려준다.
 *
 * 사용법 (9-5):
 *   @Autowired FakePgClient pg;
 *   @BeforeEach void setUp() { pg.reset(); }   ← 반드시. 모든 통합 테스트가 이 객체 하나를 같이 쓴다
 *   pg.willReject("REJECT_CARD_COMPANY");      ← 다음 승인은 거절
 *   assertThat(pg.confirmCount()).isEqualTo(1); ← 승인을 몇 번 불렀나 (멱등 확인)
 *
 * synchronized: 동시 요청 테스트에서 여러 스레드가 같이 불러도 횟수가 틀리지 않게
 */
public class FakePgClient implements PgClient {

    /** 가짜 승인 시각 (TestClockConfiguration.START + 5초) */
    public static final LocalDateTime APPROVED_AT = LocalDateTime.of(2026, 12, 7, 10, 0, 5);

    private enum Mode { APPROVE, REJECT, NO_RESPONSE }

    private Mode confirmMode;
    private String rejectCode;
    private Mode lookupMode;
    private PgPayment lookupResult;
    private int confirmCount;
    private int lookupCount;

    public FakePgClient() {
        reset();
    }

    /** 기본값: 승인은 받은 값 그대로 승인, 조회는 "결제 없음" */
    public synchronized void reset() {
        confirmMode = Mode.APPROVE;
        rejectCode = null;
        lookupMode = Mode.APPROVE;
        lookupResult = null;
        confirmCount = 0;
        lookupCount = 0;
    }

    public synchronized void willApprove() {
        confirmMode = Mode.APPROVE;
    }

    public synchronized void willReject(String code) {
        confirmMode = Mode.REJECT;
        rejectCode = code;
    }

    public synchronized void willNotRespond() {
        confirmMode = Mode.NO_RESPONSE;
    }

    /** 조회 결과. null이면 "PG에 그 결제 없음" */
    public synchronized void willFind(PgPayment payment) {
        lookupMode = Mode.APPROVE;
        lookupResult = payment;
    }

    public synchronized void willNotRespondToLookup() {
        lookupMode = Mode.NO_RESPONSE;
    }

    public synchronized int confirmCount() {
        return confirmCount;
    }

    public synchronized int lookupCount() {
        return lookupCount;
    }

    @Override
    public synchronized PgPayment confirm(String paymentKey, OrderNo orderNo, Money amount) {
        confirmCount++;
        return switch (confirmMode) {
            case APPROVE -> new PgPayment(paymentKey, orderNo.value(), PgPaymentStatus.APPROVED, amount, APPROVED_AT);
            case REJECT -> throw new PgRejectedException(rejectCode, "가짜 거절: code=" + rejectCode);
            case NO_RESPONSE -> throw new PgNoResponseException("가짜 응답 없음");
        };
    }

    @Override
    public synchronized Optional<PgPayment> findPayment(String paymentKey) {
        lookupCount++;
        if (lookupMode == Mode.NO_RESPONSE) {
            throw new PgNoResponseException("가짜 조회 응답 없음");
        }
        return Optional.ofNullable(lookupResult);
    }
}