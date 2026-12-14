package com.ttak.payout.batch;

import com.ttak.BatchRuns;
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
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 지급 배치 (FR-PAY-01, POL-18, POL-20, NFR-INT-03).
 * 지급일 2025-09-03(수). 다른 테스트가 쓰지 않는 날짜라 남은 지급이 섞이지 않는다.
 * 은행은 FakeBankClient(모의 은행 끝자리 규칙). 배치가 실제로 커밋해야 해서 @Transactional 없이, 끝나면 지운다
 */
@IntegrationTest
class PayoutJobTest {

    private static final LocalDate PAYOUT_DATE = LocalDate.of(2025, 9, 3);

    @Autowired private JobOperator jobOperator;
    @Autowired private Job payoutJob;
    @Autowired private FakeBankClient bank;
    @Autowired private AccountNumberCipher cipher;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private SettlementTestData settlements;
    private long buyerId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        clock.reset("2025-09-03T10:00:00");
        bank.reset();
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("pjobbuyer01");
        sellerId = data.seller("pjobseller01", "9090909011");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE pa FROM payout_attempt pa JOIN payout p ON p.payout_id = pa.payout_id WHERE p.seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "pjobbuyer01", "pjobseller01");
    }

    @Test
    @DisplayName("[FR-PAY-01, POL-18] 지급일이 된 것만(지난 지급일 포함) 처리: 성공 PAID, 실패 관리자 대기, 응답 없음 진행 중. 지급일 전인 것은 그대로")
    void processesDuePayouts() throws Exception {
        long ok = payout("2025-08-25", "2025-09-03", "110123456123");
        long fail = payout("2025-08-18", "2025-09-03", "110123456999");
        long noResponse = payout("2025-08-11", "2025-09-03", "110123456888");
        long overdue = payout("2025-08-04", "2025-08-27", "110123456456");   // 지난주 지급일인데 아직 READY (11-2 약점 ②)
        long future = payout("2025-09-01", "2025-09-10", "110123456123");    // 다음 주 지급일

        JobExecution execution = run();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(stepNames(execution)).containsExactly(PayoutJobConfig.STEP_NAME, PayoutJobConfig.CHECK_STEP_NAME);
        StepExecution step = step(execution);
        assertThat(step.getReadCount()).isEqualTo(4);
        assertThat(step.getWriteCount()).isEqualTo(2);        // ok, overdue
        assertThat(step.getWriteSkipCount()).isEqualTo(1);    // fail
        assertThat(step.getFilterCount()).isEqualTo(1);       // noResponse
        assertThat(status(ok)).isEqualTo("PAID");
        assertThat(status(overdue)).isEqualTo("PAID");
        assertThat(status(fail)).isEqualTo("WAITING_ADMIN");
        assertThat(status(noResponse)).isEqualTo("IN_PROGRESS");
        assertThat(status(future)).isEqualTo("READY");
    }

    @Test
    @DisplayName("[POL-18, POL-20] 30분 뒤 다시 실행하면 응답 없음 건은 조회로 완료, 이미 끝난 건은 대상이 아님. 송금은 지급마다 1번")
    void rerunCompletesUnknownWithoutResending() throws Exception {
        long ok = payout("2025-08-25", "2025-09-03", "110123456123");
        long noResponse = payout("2025-08-11", "2025-09-03", "110123456888");
        run();

        clock.reset("2025-09-03T10:30:00");
        JobExecution second = run();

        assertThat(second.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(second).getReadCount()).isEqualTo(1);   // noResponse만 (ok는 PAID라 대상 아님)
        assertThat(status(noResponse)).isEqualTo("PAID");
        assertThat(bank.transferCount(noResponse + "-1")).isEqualTo(1);
        assertThat(bank.transferCount(ok + "-1")).isEqualTo(1);
        assertThat(bank.totalTransferCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("[NFR-INT-03, 11-4 결정] 그날 완료된 지급에 성공 시도가 없으면 점검 단계에서 Job FAILED")
    void consistencyFailureFailsJob() throws Exception {
        long broken = payout("2025-08-25", "2025-09-03", "110123456123");
        // 송금 근거(성공 시도) 없이 PAID가 된 지급 (버그를 흉내 냄)
        jdbcTemplate.update("UPDATE payout SET status = 'PAID', paid_at = '2025-09-03 09:00:00' WHERE payout_id = ?", broken);
        jdbcTemplate.update("""
                UPDATE settlement s JOIN payout p ON p.settlement_id = s.settlement_id
                SET s.status = 'PAID' WHERE p.payout_id = ?""", broken);

        JobExecution execution = run();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(List.copyOf(execution.getStepExecutions()).get(1).getExitStatus().getExitDescription())
                .contains("[" + broken + "]");
    }

    @Test
    @DisplayName("[conventions 17장] payoutDate가 없거나 모르는 인자가 있으면 시작하지 않는다")
    void rejectsBadParameters() {
        assertThatThrownBy(() -> jobOperator.start(payoutJob, new JobParametersBuilder().toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
        assertThatThrownBy(() -> jobOperator.start(payoutJob, new JobParametersBuilder()
                .addLocalDate(PayoutParametersValidator.PAYOUT_DATE, PAYOUT_DATE)
                .addString("sellerId", "1")
                .toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
    }

    // =================================================================

    private JobExecution run() throws Exception {
        return BatchRuns.start(jobOperator, payoutJob, PayoutParametersValidator.PAYOUT_DATE, PAYOUT_DATE);
    }

    /** 2차 확정된 정산(기간 시작 periodStart, 1주) + 지급 대기. 계좌번호는 테스트 키로 진짜 암호화 (가짜 번호) */
    private long payout(String periodStart, String payoutDate, String accountNumber) {
        LocalDate start = LocalDate.parse(periodStart);
        long settlementId = settlements.confirmedSettlement(sellerId, start + " 00:00:00", start.plusWeeks(1) + " 00:00:00",
                10_000, payoutDate);
        jdbcTemplate.update("UPDATE settlement SET account_number_enc = ? WHERE settlement_id = ?",
                cipher.encrypt(accountNumber), settlementId);
        return jdbcTemplate.queryForObject("SELECT payout_id FROM payout WHERE settlement_id = ?", Long.class, settlementId);
    }

    private String status(long payoutId) {
        return jdbcTemplate.queryForObject("SELECT status FROM payout WHERE payout_id = ?", String.class, payoutId);
    }

    private static StepExecution step(JobExecution execution) {
        return execution.getStepExecutions().iterator().next();
    }

    private static List<String> stepNames(JobExecution execution) {
        return execution.getStepExecutions().stream().map(StepExecution::getStepName).toList();
    }
}