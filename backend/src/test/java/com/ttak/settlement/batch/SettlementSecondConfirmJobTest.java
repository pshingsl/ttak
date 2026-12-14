package com.ttak.settlement.batch;

import com.ttak.BatchRuns;
import com.ttak.IntegrationTest;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 정산 2차 확정 배치 (FR-STL-04, POL-17, T-41 + T-50).
 *
 * 기간: 2026-11-09(월) ~ 11-16(월) 00:00 미포함. 1차 확정 11/16(월), 2차 확정 11/17(화), 지급일 11/18(수).
 * [다른 기간을 쓰는 이유] 배치 실행 이력은 테스트끼리 공유된다. 1차 확정 테스트가 12-07, 11-30 주를 COMPLETED로
 * 남기므로, 여기서는 그 테스트가 쓰지 않는 11-09 주(정상 흐름)와 11-02 주(1차 확정 없음)를 쓴다.
 *
 * 스파이 없이 실제 데이터로 실패를 만든다 (계좌 없는 판매자). 그래서 다른 통합 테스트와 Spring 설정을 같이 쓴다.
 */
@IntegrationTest
class SettlementSecondConfirmJobTest {

    private static final String BUYER = "stl2buyer01";
    private static final String SELLER_A = "stl2seller01";
    private static final String SELLER_B = "stl2seller02";
    private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 9);
    private static final LocalDate NEVER_FIRST_CONFIRMED = LocalDate.of(2026, 11, 2);

    @Autowired private JobOperator jobOperator;
    @Autowired private Job settlementFirstConfirmJob;
    @Autowired private Job settlementSecondConfirmJob;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private OrderTestData data;
    private long buyerId;
    private long sellerA;
    private long sellerB;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        clock.reset("2026-11-16T02:00:00");   // 월요일 02:00 (1차 확정 시각)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member(BUYER);
        sellerA = data.seller(SELLER_A, "9595959501");
        sellerB = data.seller(SELLER_B, "9595959502");
    }

    @AfterEach
    void cleanUp() {
        for (long seller : new long[]{sellerA, sellerB}) {
            jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM settlement_failure WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM seller_account WHERE seller_id = ?", seller);
            jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", seller);
        }
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?, ?)", BUYER, SELLER_A, SELLER_B);
    }

    @Test
    @DisplayName("[T-41, T-50, POL-17] 1차 확정 뒤 2차 확정: 계좌 복사·CONFIRMED·지급일 수요일, 지급 READY가 같은 금액으로 생긴다")
    void confirmsAndCreatesReadyPayout() throws Exception {
        byte[] enc = account(sellerA);
        saleItem(sellerA, "2026-11-10 10:00:00", 10_000);
        firstConfirm(PERIOD_START);
        clock.reset("2026-11-17T02:00:00");   // 화요일 02:00

        JobExecution execution = secondConfirm(PERIOD_START);

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(execution).getWriteCount()).isEqualTo(1);

        Map<String, Object> settlement = settlement(sellerA);
        assertThat(settlement.get("status")).isEqualTo("CONFIRMED");
        assertThat(settlement.get("payout_date").toString()).isEqualTo("2026-11-18");
        assertThat(settlement.get("bank_code")).isEqualTo("004");
        assertThat((byte[]) settlement.get("account_number_enc")).isEqualTo(enc);   // 암호문 그대로
        assertThat(settlement.get("account_number_masked")).isEqualTo("000-***-***000");   // 가린 값도 그대로 (12-5)
        assertThat(settlement.get("second_confirmed_at").toString()).startsWith("2026-11-17");

        Map<String, Object> payout = jdbcTemplate.queryForMap(
                "SELECT settlement_id, amount, payout_date, status FROM payout WHERE seller_id = ?", sellerA);
        assertThat(payout.get("status")).isEqualTo("READY");
        assertThat(number(payout, "settlement_id")).isEqualTo(number(settlement, "settlement_id"));
        assertThat(number(payout, "amount")).isEqualTo(number(settlement, "payout_amount")).isEqualTo(8_800);
        assertThat(payout.get("payout_date").toString()).isEqualTo("2026-11-18");
    }

    @Test
    @DisplayName("[POL-17, 11-2 결정] 그 기간의 1차 확정 실행 이력(COMPLETED)이 없으면 아무것도 하지 않고 FAILED")
    void blockedWithoutFirstConfirm() throws Exception {
        account(sellerA);
        // 1차 확정 배치를 거치지 않은 PENDING 정산을 직접 만든다 (데이터만 있고 실행 이력은 없는 상황)
        jdbcTemplate.update("""
                INSERT INTO settlement (seller_id, period_start, period_end, status, total_sale_amount, total_fee_amount,
                    total_fee_vat_amount, total_adjustment_amount, carry_over_amount, payout_amount, first_confirmed_at,
                    created_at, updated_at)
                VALUES (?, '2026-11-02 00:00:00', '2026-11-09 00:00:00', 'PENDING', 10000, 1200, 0, 0, 0, 8800,
                    '2026-11-09 02:00:00', '2026-11-09 02:00:00', '2026-11-09 02:00:00')""", sellerA);

        JobExecution execution = secondConfirm(NEVER_FIRST_CONFIRMED);

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM settlement WHERE seller_id = ?", String.class, sellerA))
                .isEqualTo("PENDING");
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?", sellerA)).isZero();
    }

    @Test
    @DisplayName("[FR-STL-02, conventions 17장] 계좌 없는 판매자만 실패·기록, 다른 판매자는 확정. 다시 실행하면 그 판매자만, 지급은 하나씩")
    void failureIsIsolatedAndRerunIsIdempotent() throws Exception {
        account(sellerA);                                   // 판매자 B는 계좌 없음
        saleItem(sellerA, "2026-11-10 10:00:00", 10_000);
        saleItem(sellerB, "2026-11-11 10:00:00", 20_000);
        firstConfirm(PERIOD_START);
        clock.reset("2026-11-17T02:00:00");

        JobExecution first = secondConfirm(PERIOD_START);

        assertThat(first.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(first).getWriteCount()).isEqualTo(1);
        assertThat(step(first).getWriteSkipCount()).isEqualTo(1);
        assertThat(settlement(sellerB).get("status")).isEqualTo("PENDING");
        Map<String, Object> failure = jdbcTemplate.queryForMap(
                "SELECT job_name, error_message FROM settlement_failure WHERE seller_id = ?", sellerB);
        assertThat(failure.get("job_name")).isEqualTo(SettlementSecondConfirmJobConfig.JOB_NAME);
        assertThat(failure.get("error_message")).isEqualTo("BusinessException SELLER_ACCOUNT_NOT_FOUND");

        account(sellerB);                                   // 원인을 고치고 다시 실행
        JobExecution retry = secondConfirm(PERIOD_START);

        assertThat(step(retry).getWriteCount()).isEqualTo(1);   // 판매자 B만 (A는 이미 CONFIRMED라 대상 아님)
        assertThat(settlement(sellerB).get("status")).isEqualTo("CONFIRMED");
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?", sellerA)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?", sellerB)).isEqualTo(1);

        JobExecution third = secondConfirm(PERIOD_START);       // 할 일이 없으면 아무것도 바뀌지 않는다
        assertThat(step(third).getReadCount()).isZero();
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?", sellerA)).isEqualTo(1);
    }

    @Test
    @DisplayName("[11-2] periodStart가 없거나 월요일이 아니면(WEEKLY) 시작하지 않는다 (1차 확정과 같은 검사)")
    void rejectsBadPeriodStart() {
        assertThatThrownBy(() -> jobOperator.start(settlementSecondConfirmJob, new JobParametersBuilder().toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
        assertThatThrownBy(() -> jobOperator.start(settlementSecondConfirmJob, new JobParametersBuilder()
                .addLocalDate(SettlementPeriodParametersValidator.PERIOD_START, LocalDate.of(2026, 11, 11))   // 수요일
                .toJobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
    }

    // =================================================================
    // 도우미
    // =================================================================

    private void firstConfirm(LocalDate periodStart) throws Exception {
        JobExecution execution = BatchRuns.start(jobOperator, settlementFirstConfirmJob,
                SettlementPeriodParametersValidator.PERIOD_START, periodStart);
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
    }

    private JobExecution secondConfirm(LocalDate periodStart) throws Exception {
        return BatchRuns.start(jobOperator, settlementSecondConfirmJob,
                SettlementPeriodParametersValidator.PERIOD_START, periodStart);
    }

    /**
     * 판매자의 현재 계좌. 암호문은 가짜 바이트 30개 (진짜 암호화는 AccountNumberCipher 테스트 몫,
     * 여기서는 "복호화하지 않고 그대로 복사하는가"만 본다). 실제 계좌번호는 쓰지 않는다 (CLAUDE.md)
     */
    private byte[] account(long sellerId) {
        byte[] enc = new byte[30];
        for (int i = 0; i < enc.length; i++) {
            enc[i] = (byte) (sellerId + i);
        }
        jdbcTemplate.update("""
                INSERT INTO seller_account (seller_id, bank_code, account_number_enc, account_number_masked,
                    account_holder, active_flag, created_at)
                VALUES (?, '004', ?, '000-***-***000', '테스트예금주', 1, '2026-11-01 00:00:00')""", sellerId, enc);
        return enc;
    }

    /** 판매 항목 하나 (PAYABLE, 요율 12%). 1차 확정 테스트의 도우미와 같다 */
    private void saleItem(long sellerId, String confirmedAt, long amount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261116-stl2" + (++orderSeq), amount + 3_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, amount, 3_000);
        long orderItemId = data.orderItem(sellerOrderId, sellerId, data.product(sellerId), amount, 1);
        long fee = amount * 1_200 / 10_000;
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, ?, ?, 0, ?, 1200, ?, ?, 'PAYABLE', ?, ?)""",
                sellerId, orderItemId, amount, fee, amount - fee, confirmedAt, confirmedAt, confirmedAt, confirmedAt);
    }

    private Map<String, Object> settlement(long sellerId) {
        return jdbcTemplate.queryForMap("""
                SELECT settlement_id, status, payout_amount, payout_date, bank_code, account_number_enc,
                    account_number_masked, second_confirmed_at
                FROM settlement WHERE seller_id = ? AND period_start = '2026-11-09 00:00:00'""", sellerId);
    }

    private static StepExecution step(JobExecution execution) {
        return execution.getStepExecutions().iterator().next();
    }

    private int count(String sql, long arg) {
        return jdbcTemplate.queryForObject(sql, Integer.class, arg);
    }

    private static long number(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }
}