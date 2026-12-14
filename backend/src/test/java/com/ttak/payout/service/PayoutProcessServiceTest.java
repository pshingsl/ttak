package com.ttak.payout.service;

import com.ttak.IntegrationTest;
import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.payout.client.FakeBankClient;
import com.ttak.payout.domain.PayoutAttempt;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 지급 하나의 처리 (FR-PAY-01 ~ 03, POL-20, T-51 ~ T-54, T-60 ~ T-63, T-44).
 * 핵심:
 *  - 응답이 없던 송금(888)은 다시 보내지 않고 조회해서 성공을 확인한다 → 중복 송금 0건
 *  - 은행은 트랜잭션 밖에서 부른다 (POL-30)
 *  - 지급 완료와 정산 완료는 함께 (T-53 + T-44)
 *
 * 은행은 FakeBankClient(모의 은행과 같은 끝자리 규칙). 계좌번호는 테스트 키로 진짜 암호화해서 넣는다 (복호화까지 확인).
 * 트랜잭션 두 개가 실제로 커밋돼야 해서 @Transactional 없이, 끝나면 지운다.
 */
@IntegrationTest
class PayoutProcessServiceTest {

    private static final String NOW = "2026-12-16T10:00:00";   // 지급일 수요일 10:00

    @Autowired private PayoutProcessService service;
    @Autowired private FakeBankClient bank;
    @Autowired private AccountNumberCipher cipher;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private SettlementTestData settlements;
    private long buyerId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        clock.reset(NOW);
        bank.reset();
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("poutbuyer01");
        sellerId = data.seller("poutseller01", "9090909001");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE pa FROM payout_attempt pa JOIN payout p ON p.payout_id = pa.payout_id WHERE p.seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "poutbuyer01", "poutseller01");
    }

    @Test
    @DisplayName("[T-51, T-60, T-61, T-53, T-44] 성공: 시도 1번 SUCCEEDED, 지급 PAID(완료 시각), 정산 PAID. 은행은 트랜잭션 밖에서 1번")
    void success() {
        long payoutId = payout("110123456123");

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.PAID);

        Map<String, Object> attempt = onlyAttempt(payoutId);
        assertThat(attempt.get("status")).isEqualTo("SUCCEEDED");
        assertThat(attempt.get("idempotency_key")).isEqualTo(payoutId + "-1");
        assertThat((String) attempt.get("bank_transaction_id")).startsWith("FAKE-");
        assertThat(payoutStatus(payoutId)).isEqualTo("PAID");
        assertThat(jdbcTemplate.queryForObject("SELECT paid_at FROM payout WHERE payout_id = ?", String.class, payoutId))
                .startsWith("2026-12-16");
        assertThat(settlementStatus(payoutId)).isEqualTo("PAID");
        assertThat(bank.totalTransferCount()).isEqualTo(1);
        assertThat(bank.calledInsideTransaction()).isFalse();   // POL-30
    }

    @Test
    @DisplayName("[T-54, POL-20 P1] 명확한 실패(999) 1번이면 관리자 확인 대기. 정산은 CONFIRMED로 남는다")
    void failureWaitsForAdmin() {
        long payoutId = payout("110123456999");

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.WAITING_ADMIN);

        Map<String, Object> attempt = onlyAttempt(payoutId);
        assertThat(attempt.get("status")).isEqualTo("FAILED");
        assertThat(attempt.get("bank_response_code")).isEqualTo("INVALID_ACCOUNT");
        assertThat(payoutStatus(payoutId)).isEqualTo("WAITING_ADMIN");
        assertThat(settlementStatus(payoutId)).isEqualTo("CONFIRMED");

        // 다시 실행해도 관리자 확인 대기는 건드리지 않는다 (재지급은 P2)
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.SKIPPED);
        assertThat(bank.totalTransferCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("[POL-20, T-62, T-63] 응답 없음(888): 시도 UNKNOWN → 다음 실행은 다시 보내지 않고 조회 → 성공 확인. 송금은 1번뿐")
    void noResponseIsLookedUpNotResent() {
        long payoutId = payout("110123456888");

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);
        assertThat(onlyAttempt(payoutId).get("status")).isEqualTo("UNKNOWN");
        assertThat(payoutStatus(payoutId)).isEqualTo("IN_PROGRESS");

        clock.reset("2026-12-16T10:30:00");   // 30분 뒤 다음 실행
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.PAID);

        assertThat(onlyAttempt(payoutId).get("status")).isEqualTo("SUCCEEDED");   // 새 시도 없이 같은 시도가 성공으로
        assertThat(bank.transferCount(payoutId + "-1")).isEqualTo(1);
        assertThat(bank.totalTransferCount()).isEqualTo(1);                       // 중복 송금 0건
        assertThat(bank.lookUpCount()).isEqualTo(1);
        assertThat(settlementStatus(payoutId)).isEqualTo("PAID");
    }

    @Test
    @DisplayName("[FR-PAY-05, #12 결정] 점검 중(777): DEFERRED는 횟수에 안 세고 다음 실행에 새 번호로 다시 보낸다. 관리자 대기로 안 감")
    void maintenanceIsDeferred() {
        long payoutId = payout("110123456777");

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);
        clock.reset("2026-12-16T10:30:00");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);

        List<Map<String, Object>> attempts = attempts(payoutId);
        assertThat(attempts).extracting(a -> a.get("status")).containsExactly("DEFERRED", "DEFERRED");
        assertThat(attempts).extracting(a -> a.get("idempotency_key")).containsExactly(payoutId + "-1", payoutId + "-2");
        assertThat(payoutStatus(payoutId)).isEqualTo("IN_PROGRESS");
    }

    @Test
    @DisplayName("[#12 결정] 방금 요청한 시도(REQUESTED)가 있으면 건드리지 않는다: 다른 실행이 보내는 중일 수 있음. 은행 호출 0번")
    void freshRequestedIsLeftAlone() {
        long payoutId = payout("110123456123");
        requestedAttempt(payoutId, "2026-12-16 09:58:00");   // 2분 전 (기준 5분)

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.SKIPPED);

        assertThat(bank.totalTransferCount()).isZero();
        assertThat(bank.lookUpCount()).isZero();
        assertThat(onlyAttempt(payoutId).get("status")).isEqualTo("REQUESTED");
    }

    @Test
    @DisplayName("[POL-20] 오래된 요청함 시도(앱이 은행 호출 중 멈춤): 다시 보내지 않고 조회. 은행에 기록이 있으면 성공")
    void staleRequestedIsLookedUp() {
        long payoutId = payout("110123456123");
        requestedAttempt(payoutId, "2026-12-16 09:50:00");   // 10분 전
        bank.givenRecordedSuccess(payoutId + "-1");          // 은행은 실제로 받았었다

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.PAID);

        assertThat(bank.totalTransferCount()).isZero();
        assertThat(onlyAttempt(payoutId).get("status")).isEqualTo("SUCCEEDED");
    }

    @Test
    @DisplayName("[POL-20 조회 규칙] 오래된 요청함 시도를 조회했는데 기록이 없으면 명확한 실패 → P1은 관리자 확인 대기")
    void staleRequestedNotFoundFails() {
        long payoutId = payout("110123456123");
        requestedAttempt(payoutId, "2026-12-16 09:50:00");

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.WAITING_ADMIN);

        Map<String, Object> attempt = onlyAttempt(payoutId);
        assertThat(attempt.get("status")).isEqualTo("FAILED");
        assertThat(attempt.get("bank_response_code")).isEqualTo("NOT_FOUND");
        assertThat(bank.totalTransferCount()).isZero();
    }

    @Test
    @DisplayName("이미 지급 완료된 지급은 다시 처리하지 않는다 (은행 호출 0번)")
    void paidIsSkipped() {
        long payoutId = payout("110123456123");
        service.process(payoutId);
        bank.reset();

        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.SKIPPED);
        assertThat(bank.totalTransferCount()).isZero();
    }

    // =================================================================
    // 도우미
    // =================================================================

    /**
     * 2차 확정된 정산 + 지급 대기(READY). 정산에 고정된 계좌번호는 테스트 키로 진짜 암호화한다 (가짜 계좌번호, CLAUDE.md)
     * @return payoutId
     */
    private long payout(String accountNumber) {
        long settlementId = settlements.confirmedSettlement(sellerId, "2026-12-07 00:00:00", "2026-12-14 00:00:00",
                10_000, "2026-12-16");
        jdbcTemplate.update("UPDATE settlement SET account_number_enc = ? WHERE settlement_id = ?",
                cipher.encrypt(accountNumber), settlementId);
        return jdbcTemplate.queryForObject("SELECT payout_id FROM payout WHERE settlement_id = ?", Long.class, settlementId);
    }

    /** 앞 실행이 저장만 하고 결과를 못 남긴 시도 (지급은 IN_PROGRESS) */
    private void requestedAttempt(long payoutId, String requestedAt) {
        jdbcTemplate.update("UPDATE payout SET status = 'IN_PROGRESS' WHERE payout_id = ?", payoutId);
        jdbcTemplate.update("""
                INSERT INTO payout_attempt (payout_id, attempt_no, idempotency_key, status, requested_at)
                VALUES (?, 1, ?, 'REQUESTED', ?)""", payoutId, PayoutAttempt.keyOf(payoutId, 1), requestedAt);
    }

    private List<Map<String, Object>> attempts(long payoutId) {
        return jdbcTemplate.queryForList("""
                SELECT attempt_no, idempotency_key, status, bank_response_code, bank_transaction_id
                FROM payout_attempt WHERE payout_id = ? ORDER BY attempt_no""", payoutId);
    }

    private Map<String, Object> onlyAttempt(long payoutId) {
        List<Map<String, Object>> list = attempts(payoutId);
        assertThat(list).hasSize(1);
        return list.get(0);
    }

    private String payoutStatus(long payoutId) {
        return jdbcTemplate.queryForObject("SELECT status FROM payout WHERE payout_id = ?", String.class, payoutId);
    }

    private String settlementStatus(long payoutId) {
        return jdbcTemplate.queryForObject("""
                SELECT s.status FROM settlement s JOIN payout p ON p.settlement_id = s.settlement_id
                WHERE p.payout_id = ?""", String.class, payoutId);
    }
}