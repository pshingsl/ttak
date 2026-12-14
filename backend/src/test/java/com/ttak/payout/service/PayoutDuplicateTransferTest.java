package com.ttak.payout.service;

import com.ttak.ConcurrentCalls;
import com.ttak.IntegrationTest;
import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.payout.client.FakeBankClient;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 중복 송금 시나리오 (NFR-INT-03 "중복 지급 0건", POL-20, POL-30, #12 12-6).
 * PayoutProcessServiceTest가 "결과별 한 번의 처리"를 본다면, 여기는 겹치고·멈추고·장애가 이어지는 상황에서
 * **은행 송금 호출이 멱등 키마다 정확히 1번**인지를 본다. 모든 테스트의 마지막 확인은 bank.transferCount(...) == 1.
 *
 * 은행은 FakeBankClient (끝자리 규칙 + 장애 흉내). 트랜잭션이 실제로 커밋돼야 해서 @Transactional 없이, 끝나면 지운다.
 */
@IntegrationTest
class PayoutDuplicateTransferTest {

    private static final String NOW = "2026-12-16T10:00:00";   // 지급일 수요일 10:00 (요청함 시도를 조회하는 기준은 5분)
    private static final LocalDate FIRST_PERIOD_START = LocalDate.of(2026, 11, 2);

    @Autowired private PayoutProcessService service;
    @Autowired private FakeBankClient bank;
    @Autowired private AccountNumberCipher cipher;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private SettlementTestData settlements;
    private long sellerId;
    private int periodSeq;

    @BeforeEach
    void setUp() {
        clock.reset(NOW);
        bank.reset();
        OrderTestData data = new OrderTestData(jdbcTemplate);
        long buyerId = data.member("pdupbuyer01");
        sellerId = data.seller("pdupseller01", "9090909021");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE pa FROM payout_attempt pa JOIN payout p ON p.payout_id = pa.payout_id WHERE p.seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "pdupbuyer01", "pdupseller01");
    }

    @Test
    @DisplayName("[NFR-INT-03, POL-20] 같은 지급을 동시에 5번 처리: 지급 잠금으로 줄을 서고, 송금 1번·시도 1개·지급 완료")
    void samePayoutAtOnce() throws Exception {
        long payoutId = payout("110123456123");

        List<String> results = ConcurrentCalls.run(5, i -> () -> service.process(payoutId));

        assertThat(results).containsOnly(ConcurrentCalls.OK);   // 잠금 대기 후 건너뜀일 뿐, 오류·교착 없음
        assertThat(bank.transferCount(payoutId + "-1")).isEqualTo(1);
        assertThat(bank.totalTransferCount()).isEqualTo(1);
        assertThat(attemptStatuses(payoutId)).containsExactly("SUCCEEDED");
        assertThat(payoutStatus(payoutId)).isEqualTo("PAID");
    }

    @Test
    @DisplayName("[#12 결정, POL-20] 실행 두 개가 겹쳐 같은 지급들을 반대 순서로 처리해도: 지급마다 송금 1번, 시도 1개")
    void overlappingRuns() throws Exception {
        long ok = payout("110123456123");
        long noResponse = payout("110123456888");
        long fail = payout("110123456999");
        List<Long> forward = List.of(ok, noResponse, fail);
        List<Long> backward = List.of(fail, noResponse, ok);

        // 스케줄러는 겹치면 건너뛰지만(12-4), 수동 실행·서버 두 대 등으로 겹쳐도 은행 송금은 늘지 않아야 한다
        List<String> results = ConcurrentCalls.run(2, i -> () -> {
            for (long payoutId : i == 0 ? forward : backward) {
                service.process(payoutId);
            }
            return null;
        });

        assertThat(results).containsOnly(ConcurrentCalls.OK);
        for (long payoutId : forward) {
            assertThat(bank.transferCount(payoutId + "-1")).as("payoutId=%d", payoutId).isEqualTo(1);
            assertThat(attemptStatuses(payoutId)).as("payoutId=%d", payoutId).hasSize(1);
        }
        assertThat(bank.totalTransferCount()).isEqualTo(3);
        assertThat(payoutStatus(ok)).isEqualTo("PAID");
        assertThat(payoutStatus(fail)).isEqualTo("WAITING_ADMIN");
        // 응답 없음은 늦게 온 실행이 바로 조회해 완료할 수도, 다음 실행까지 진행 중일 수도 있다 (어느 쪽도 송금은 1번)
        assertThat(payoutStatus(noResponse)).isIn("PAID", "IN_PROGRESS");
    }

    @Test
    @DisplayName("[POL-20, POL-30] 은행은 처리했는데 앱이 결과를 받기 전에 멈춤: 5분 안에는 건드리지 않고, 5분 뒤 조회로 완료. 다시 보내지 않음")
    void crashAfterBankAccepted() {
        long payoutId = payout("110123456123");
        bank.crashAfterNextTransfer();

        assertThatThrownBy(() -> service.process(payoutId)).isInstanceOf(IllegalStateException.class);
        assertThat(attemptStatuses(payoutId)).containsExactly("REQUESTED");   // 시도는 은행 호출 전에 커밋돼 남아 있다
        assertThat(payoutStatus(payoutId)).isEqualTo("IN_PROGRESS");

        // 30초 뒤 다음 처리: 아직 보내는 중일 수 있으니 기다린다 (보내지도 조회하지도 않음)
        clock.reset("2026-12-16T10:00:30");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.SKIPPED);
        assertThat(bank.lookUpCount()).isZero();

        // 30분 뒤 다음 실행: 오래된 요청함 시도 → 조회 → 은행 기록이 성공 → 지급·정산 완료
        clock.reset("2026-12-16T10:30:00");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.PAID);

        assertThat(bank.transferCount(payoutId + "-1")).isEqualTo(1);
        assertThat(bank.totalTransferCount()).isEqualTo(1);
        assertThat(bank.lookUpCount()).isEqualTo(1);
        assertThat(attemptStatuses(payoutId)).containsExactly("SUCCEEDED");
        assertThat(settlementStatus(payoutId)).isEqualTo("PAID");
    }

    @Test
    @DisplayName("[POL-20] 응답 없음 뒤 조회도 두 번 결과를 모름(은행 장애): 그동안 새로 보내지 않고 기다리다가, 세 번째 조회로 완료")
    void lookUpKeepsFailing() {
        long payoutId = payout("110123456888");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);   // 송금 → 응답 없음
        bank.lookUpUnknownTimes(2);

        clock.reset("2026-12-16T10:30:00");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);   // 조회 → 모름
        clock.reset("2026-12-16T11:00:00");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.IN_PROGRESS);   // 조회 → 모름
        clock.reset("2026-12-16T11:30:00");
        assertThat(service.process(payoutId)).isEqualTo(PayoutProcessService.Result.PAID);          // 조회 → 성공

        assertThat(bank.transferCount(payoutId + "-1")).isEqualTo(1);
        assertThat(bank.totalTransferCount()).isEqualTo(1);
        assertThat(bank.lookUpCount()).isEqualTo(3);
        assertThat(attemptStatuses(payoutId)).containsExactly("SUCCEEDED");   // 결과를 모르는 동안 새 시도가 생기지 않았다
    }

    // =================================================================
    // 도우미
    // =================================================================

    /**
     * 2차 확정된 정산 + 지급 대기(READY). 부를 때마다 다른 정산 기간(1주씩)이라 같은 판매자로 여러 개를 만들 수 있다.
     * 계좌번호는 테스트 키로 진짜 암호화한다 (가짜 계좌번호, CLAUDE.md)
     * @return payoutId
     */
    private long payout(String accountNumber) {
        LocalDate start = FIRST_PERIOD_START.plusWeeks(periodSeq++);   // 11-02, 11-09, 11-16 (월요일)
        long settlementId = settlements.confirmedSettlement(sellerId, start + " 00:00:00",
                start.plusWeeks(1) + " 00:00:00", 10_000, "2026-12-16");
        jdbcTemplate.update("UPDATE settlement SET account_number_enc = ? WHERE settlement_id = ?",
                cipher.encrypt(accountNumber), settlementId);
        return jdbcTemplate.queryForObject("SELECT payout_id FROM payout WHERE settlement_id = ?", Long.class, settlementId);
    }

    private List<String> attemptStatuses(long payoutId) {
        return jdbcTemplate.queryForList("SELECT status FROM payout_attempt WHERE payout_id = ? ORDER BY attempt_no",
                String.class, payoutId);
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