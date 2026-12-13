package com.ttak.settlement.batch;

import com.ttak.BatchRuns;
import com.ttak.IntegrationTest;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 확정 배치 끝의 정합성 점검 단계 (NFR-INT-02 ~ 04, 11-4 결정: 틀리면 ERROR 로그 + Job FAILED).
 * 핵심 흐름: 1차 확정 점검 실패 → 2차 확정이 게이트에 막힘 → 데이터를 고치고 1차를 다시 → 2차 진행.
 *
 * 기간은 다른 테스트가 쓰지 않는 2026-10-05 주. 배치가 실제로 커밋하는 것을 봐야 해서 @Transactional 없이,
 * 끝나면 만든 데이터를 지운다 (실행 이력 BATCH_*는 남아서 BatchRuns로 매번 새 실행)
 */
@IntegrationTest
class SettlementConsistencyJobTest {

    private static final LocalDate PERIOD_START = LocalDate.of(2026, 10, 5);

    @Autowired private JobOperator jobOperator;
    @Autowired private Job settlementFirstConfirmJob;
    @Autowired private Job settlementSecondConfirmJob;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private SettlementTestData settlements;
    private long buyerId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        clock.reset("2026-10-12T02:00:00");   // 월요일 02:00 (1차 확정 시각)
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("stcjobbuyer01");
        sellerId = data.seller("stcjobseller01", "9898989811");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
        settlements.account(sellerId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement_failure WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_account WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "stcjobbuyer01", "stcjobseller01");
    }

    @Test
    @DisplayName("[11-4] 점검 통과면 1차·2차 모두 COMPLETED. 단계는 확정 → 점검 순서")
    void cleanRunCompletes() throws Exception {
        settlements.saleItem(sellerId, null, "2026-10-06 10:00:00", 10_000);

        JobExecution first = run(settlementFirstConfirmJob);
        clock.reset("2026-10-13T02:00:00");
        JobExecution second = run(settlementSecondConfirmJob);

        assertThat(first.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(stepNames(first)).containsExactly(SettlementFirstConfirmJobConfig.STEP_NAME,
                SettlementFirstConfirmJobConfig.CHECK_STEP_NAME);
        assertThat(second.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(stepNames(second)).containsExactly(SettlementSecondConfirmJobConfig.STEP_NAME,
                SettlementSecondConfirmJobConfig.CHECK_STEP_NAME);
    }

    @Test
    @DisplayName("[11-4 결정] 1차 점검 실패 → Job FAILED(정산은 커밋됨) → 2차는 게이트에 막힘 → 고치고 1차 다시 → 2차 진행")
    void failedCheckBlocksSecondConfirmUntilFixed() throws Exception {
        settlements.saleItem(sellerId, null, "2026-10-06 10:00:00", 10_000);
        long missing = settlements.confirmedOrderItemWithoutSettlementItem(sellerId, "2026-10-07 10:00:00", 5_000);

        JobExecution first = run(settlementFirstConfirmJob);

        assertThat(first.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(step(first, 0).getStatus()).isEqualTo(BatchStatus.COMPLETED);   // 확정 단계는 끝남 (판매자마다 커밋)
        assertThat(step(first, 0).getWriteCount()).isEqualTo(1);
        assertThat(step(first, 1).getStatus()).isEqualTo(BatchStatus.FAILED);      // 점검 단계에서 멈춤
        assertThat(step(first, 1).getExitStatus().getExitDescription()).contains("[" + missing + "]");

        clock.reset("2026-10-13T02:00:00");
        JobExecution blocked = run(settlementSecondConfirmJob);
        assertThat(blocked.getStatus()).isEqualTo(BatchStatus.FAILED);   // 1차 COMPLETED 이력이 없어서 (11-2 게이트)
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?")).isZero();

        // 고침: 빠진 판매 항목을 넣는다 (운영에서는 원인을 찾아 고친 뒤 기록). 이번 정산은 이미 있어서 다음 정산으로 간다 (POL-16)
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, 5000, 600, 0, 4400, 1200, '2026-10-07 10:00:00', '2026-10-05 00:00:00', 'PAYABLE',
                    '2026-10-13 01:00:00', '2026-10-13 01:00:00')""", sellerId, missing);
        clock.reset("2026-10-13T01:30:00");
        JobExecution retry = run(settlementFirstConfirmJob);
        assertThat(retry.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        clock.reset("2026-10-13T02:00:00");
        JobExecution second = run(settlementSecondConfirmJob);
        assertThat(second.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?")).isEqualTo(1);
    }

    // =================================================================

    private JobExecution run(Job job) throws Exception {
        return BatchRuns.start(jobOperator, job, SettlementPeriodParametersValidator.PERIOD_START, PERIOD_START);
    }

    private static StepExecution step(JobExecution execution, int index) {
        return List.copyOf(execution.getStepExecutions()).get(index);
    }

    private static List<String> stepNames(JobExecution execution) {
        return execution.getStepExecutions().stream().map(StepExecution::getStepName).toList();
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class, sellerId);
    }
}