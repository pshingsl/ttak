package com.ttak.settlement.batch;

import com.ttak.BatchRuns;
import com.ttak.IntegrationTest;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.service.SettlementFirstConfirmService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * 정산 1차 확정 배치 (FR-STL-01 ~ 03, POL-16, T-40, T-31).
 * conventions.md 17장의 배치 필수 테스트: 같은 인자 두 번, 실패 후 다시 실행, 기간 경계(일요일 23:59:59 / 월요일 00:00:00).
 *
 * 기간: 2026-12-07(월) ~ 2026-12-14(월) 00:00 미포함 → 마감 = 12/14 00:00
 *
 * [@MockitoSpyBean] 한 판매자만 실패시키려고 서비스를 감시 객체(spy)로 바꾼다. 평소에는 진짜 메서드를 그대로 부르고,
 * 정한 판매자에게만 예외를 던지게 할 수 있다. 실제 데이터로는 실패를 만들기 어렵다 (DB CHECK가 잘못된 데이터를 막아서).
 * 스파이 때문에 이 클래스는 다른 테스트와 Spring 설정이 달라 따로 한 번 더 뜬다 (조금 느림).
 */
@IntegrationTest
class SettlementFirstConfirmJobTest {

    private static final String BUYER = "stl1buyer01";
    private static final String SELLER_A = "stl1seller01";
    private static final String SELLER_B = "stl1seller02";
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 12, 7);

    @Autowired private JobOperator jobOperator;
    @Autowired private Job settlementFirstConfirmJob;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;
    @MockitoSpyBean private SettlementFirstConfirmService service;

    private OrderTestData data;
    private long buyerId;
    private long sellerA;
    private long sellerB;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        clock.reset("2026-12-14T02:00:00");   // 월요일 02:00 (1차 확정 시각)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member(BUYER);
        sellerA = data.seller(SELLER_A, "9494949401");
        sellerB = data.seller(SELLER_B, "9494949402");
    }

    @AfterEach
    void cleanUp() {
        reset(service);
        for (long seller : new long[]{sellerA, sellerB}) {
            jdbcTemplate.update("DELETE FROM settlement_failure WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", seller);
        }
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?, ?)", BUYER, SELLER_A, SELLER_B);
    }

    @Test
    @DisplayName("[FR-STL-01, POL-16] 마감 이전·미정산 항목을 판매자별로 묶어 PENDING 정산. 일요일 23:59:59는 포함, 월요일 00:00:00은 다음 정산")
    void createsPendingSettlementPerSeller() throws Exception {
        long a1 = saleItem(sellerA, "2026-12-08 10:00:00", 10_000);   // 이번 기간
        long a2 = saleItem(sellerA, "2026-12-13 23:59:59", 20_000);   // 이번 기간 마지막 1초 (포함)
        long late = saleItem(sellerA, "2026-11-30 10:00:00", 5_000);  // 지난 기간인데 아직 정산 안 됨 (포함, POL-16)
        long next = saleItem(sellerA, "2026-12-14 00:00:00", 7_000);  // 마감 시각 정각 (다음 정산)
        long b1 = saleItem(sellerB, "2026-12-09 10:00:00", 10_000);

        JobExecution execution = run();

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(execution).getWriteCount()).isEqualTo(2);   // 판매자 두 명

        // 판매자 A: 10,000 + 20,000 + 5,000 = 35,000, 수수료 12% = 4,200, 최종 30,800
        Map<String, Object> settlementA = settlement(sellerA);
        assertThat(settlementA.get("status")).isEqualTo("PENDING");
        assertThat(number(settlementA, "total_sale_amount")).isEqualTo(35_000);
        assertThat(number(settlementA, "total_fee_amount")).isEqualTo(4_200);
        assertThat(number(settlementA, "payout_amount")).isEqualTo(30_800);
        long settlementIdA = number(settlementA, "settlement_id");
        assertThat(itemSettlement(a1)).isEqualTo(settlementIdA);
        assertThat(itemSettlement(a2)).isEqualTo(settlementIdA);
        assertThat(itemSettlement(late)).isEqualTo(settlementIdA);
        assertThat(itemStatus(next)).isEqualTo("PAYABLE");   // 다음 주 정산에서

        // 판매자 B는 자기 정산
        assertThat(number(settlement(sellerB), "payout_amount")).isEqualTo(8_800);
        assertThat(itemSettlement(b1)).isEqualTo(number(settlement(sellerB), "settlement_id"));

        // 정합성: 정산의 최종 금액 = 들어간 항목의 정산 금액 합 (NFR-INT-04, 11-0 약점 1)
        assertThat(jdbcTemplate.queryForObject(
                "SELECT SUM(settle_amount) FROM settlement_item WHERE settlement_id = ?", Long.class, settlementIdA))
                .isEqualTo(30_800L);
    }

    @Test
    @DisplayName("[FR-STL-03, POL-29] 같은 기간으로 다시 시작하면 막히고, 수동 실행으로 다시 돌려도 정산이 하나 더 생기지 않는다")
    void runningTwiceCreatesNothingNew() throws Exception {
        saleItem(sellerA, "2026-12-08 10:00:00", 10_000);
        JobParametersBuilder same = new JobParametersBuilder()
                .addLocalDate(SettlementPeriodParametersValidator.PERIOD_START, LocalDate.of(2026, 11, 30));
        // 이 테스트만 같은 인자를 직접 넣는다 (11-30 주: 다른 테스트가 쓰지 않는 기간)
        saleItem(sellerA, "2026-12-01 10:00:00", 3_000);
        jobOperator.start(settlementFirstConfirmJob, same.toJobParameters());

        assertThatThrownBy(() -> jobOperator.start(settlementFirstConfirmJob, same.toJobParameters()))
                .isInstanceOf(JobInstanceAlreadyCompleteException.class);

        JobExecution manual = BatchRuns.start(jobOperator, settlementFirstConfirmJob,
                SettlementPeriodParametersValidator.PERIOD_START, LocalDate.of(2026, 11, 30));
        assertThat(step(manual).getWriteCount()).isZero();
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?", sellerA)).isEqualTo(1);
        // 11-30 주 정산에는 12/01 항목만. 12/08 항목은 그 주 정산(12-07)을 기다린다
        assertThat(count("SELECT COUNT(*) FROM settlement_item WHERE seller_id = ? AND status = 'PAYABLE'", sellerA))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("[FR-STL-02] 한 판매자가 실패해도 다른 판매자는 정산되고, 실패는 settlement_failure에 남는다. 다시 실행하면 실패한 판매자만 처리")
    void failureIsIsolatedAndRecorded() throws Exception {
        long brokenItem = saleItem(sellerA, "2026-12-08 10:00:00", 10_000);
        saleItem(sellerB, "2026-12-08 10:00:00", 10_000);
        doThrow(new IllegalStateException("테스트용 실패 sellerId=" + sellerA))
                .when(service).confirmSeller(eq(sellerA), any(SettlementPeriod.class));

        JobExecution first = run();

        assertThat(first.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(first).getWriteCount()).isEqualTo(1);
        assertThat(step(first).getWriteSkipCount()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?", sellerA)).isZero();
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?", sellerB)).isEqualTo(1);
        assertThat(itemStatus(brokenItem)).isEqualTo("PAYABLE");

        Map<String, Object> failure = jdbcTemplate.queryForMap(
                "SELECT job_execution_id, job_name, error_message FROM settlement_failure WHERE seller_id = ?", sellerA);
        assertThat(number(failure, "job_execution_id")).isEqualTo(first.getId());
        assertThat(failure.get("job_name")).isEqualTo(SettlementFirstConfirmJobConfig.JOB_NAME);
        assertThat(failure.get("error_message")).isEqualTo("IllegalStateException");   // 메시지(값)는 남기지 않음

        reset(service);   // 원인이 고쳐졌다고 보고 다시 실행
        JobExecution retry = run();
        assertThat(step(retry).getWriteCount()).isEqualTo(1);   // 판매자 A만 (B는 이미 정산 있음)
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?", sellerA)).isEqualTo(1);
    }

    @Test
    @DisplayName("[11-1] periodStart가 없거나 월요일이 아니면(WEEKLY) 시작하지 않는다")
    void rejectsBadPeriodStart() {
        assertThatThrownBy(() -> jobOperator.start(settlementFirstConfirmJob, new JobParametersBuilder().toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
        assertThatThrownBy(() -> jobOperator.start(settlementFirstConfirmJob, new JobParametersBuilder()
                .addLocalDate(SettlementPeriodParametersValidator.PERIOD_START, LocalDate.of(2026, 12, 9))   // 수요일
                .toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
    }

    // =================================================================
    // 도우미
    // =================================================================

    private JobExecution run() throws Exception {
        return BatchRuns.start(jobOperator, settlementFirstConfirmJob,
                SettlementPeriodParametersValidator.PERIOD_START, PERIOD_START);
    }

    private static StepExecution step(JobExecution execution) {
        return execution.getStepExecutions().iterator().next();
    }

    /**
     * 판매자의 판매 항목 하나 (PAYABLE, 요율 12%). 주문 상품도 함께 만든다 (정산 항목의 외래 키).
     * 구매 확정 흐름은 #10 테스트가 확인했다. 여기서는 정산 기준 시각만 정해서 넣는다
     */
    private long saleItem(long sellerId, String confirmedAt, long amount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261214-stl1" + (++orderSeq), amount + 3_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, amount, 3_000);
        long orderItemId = data.orderItem(sellerOrderId, sellerId, data.product(sellerId), amount, 1);
        long fee = amount * 1_200 / 10_000;
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, ?, ?, 0, ?, 1200, ?, ?, 'PAYABLE', ?, ?)""",
                sellerId, orderItemId, amount, fee, amount - fee, confirmedAt, confirmedAt, confirmedAt, confirmedAt);
        return jdbcTemplate.queryForObject("SELECT settlement_item_id FROM settlement_item WHERE order_item_id = ?",
                Long.class, orderItemId);
    }

    private Map<String, Object> settlement(long sellerId) {
        return jdbcTemplate.queryForMap("""
                SELECT settlement_id, status, total_sale_amount, total_fee_amount, payout_amount
                FROM settlement WHERE seller_id = ? AND period_start = '2026-12-07 00:00:00'""", sellerId);
    }

    private Long itemSettlement(long settlementItemId) {
        return jdbcTemplate.queryForObject("SELECT settlement_id FROM settlement_item WHERE settlement_item_id = ?",
                Long.class, settlementItemId);
    }

    private String itemStatus(long settlementItemId) {
        return jdbcTemplate.queryForObject("SELECT status FROM settlement_item WHERE settlement_item_id = ?",
                String.class, settlementItemId);
    }

    private int count(String sql, long arg) {
        return jdbcTemplate.queryForObject(sql, Integer.class, arg);
    }

    private static long number(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }
}