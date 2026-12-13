package com.ttak.order.batch;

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
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 자동 구매 확정 배치 (FR-CNF-02, FR-CNF-03, T-22, POL-28, POL-29, V-04).
 * conventions.md 17장의 배치 필수 테스트: 같은 인자 두 번 실행, 실패 후 다시 실행.
 * <p>
 * [@Transactional을 붙이지 않는 이유]
 * Spring Batch는 실행 이력을 저장할 때 이미 열린 트랜잭션이 있으면 시작을 거부한다.
 * 그리고 이 배치는 상품마다 따로 커밋하는 것(실패 격리)이 핵심이라, 진짜로 커밋되는 상태에서 확인해야 한다.
 * * 대신 @AfterEach에서 만든 데이터를 지운다. 배치 실행 이력(BATCH_*)은 남는다:
 * * 그래서 BatchRuns.start로 매번 새 실행을 만든다. "같은 인자 두 번"을 확인할 때만 직접 같은 인자를 넣는다 (sameDateTwice).
 */
@IntegrationTest
class PurchaseAutoConfirmJobTest {

    private static final String BUYER = "autobuyer01";
    private static final String SELLER = "autoseller01";

    @Autowired
    private JobOperator jobOperator;
    @Autowired
    private Job purchaseAutoConfirmJob;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TestClock clock;

    private OrderTestData data;
    private long buyerId;
    private long sellerId;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        clock.reset("2026-12-18T00:10:00");   // 처리 시각 (스케줄러가 00:10에 시작하는 상황)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member(BUYER);
        sellerId = data.seller(SELLER, "9191919101");
    }

    @AfterEach
    void cleanUp() {
        // 외래 키 순서: 정산 항목 → 주문 상품 → 판매자별 주문 → 결제 → 상품 → 판매자 → 회원
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", BUYER, SELLER);
    }

    @Test
    @DisplayName("[FR-CNF-02, FR-CNF-03] 기준일 00:00까지 예정된 상품만 AUTO로 확정. 확정 시각은 예정 시각, 처리 시각은 실제 시각, 정산 항목도 생김")
    void confirmsDueItems() throws Exception {
        long due = deliveredOrder("2026-12-18 00:00:00", 2)[0];       // 대상 (같은 판매자별 주문에 상품 2개)
        long notYet = deliveredOrder("2026-12-19 00:00:00", 1)[0];    // 내일 대상

        JobExecution execution = BatchRuns.start(jobOperator, purchaseAutoConfirmJob,
                PurchaseAutoConfirmJobConfig.TARGET_DATE, LocalDate.of(2026, 12, 18));

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(execution).getWriteCount()).isEqualTo(2);

        Map<String, Object> item = itemRow(due);
        assertThat(item.get("status")).isEqualTo("CONFIRMED");
        assertThat(item.get("confirm_type")).isEqualTo("AUTO");
        assertThat(time("SELECT confirmed_at FROM order_item WHERE order_item_id = ?", due))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 0, 0));      // 규칙상 시각 (POL-09)
        assertThat(time("SELECT confirm_processed_at FROM order_item WHERE order_item_id = ?", due))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 0, 10));     // 실제 처리 시각
        assertThat(itemRow(notYet).get("status")).isEqualTo("ORDERED");

        // T-30: 판매 2 + 배송비 1, 정산 기준 시각도 규칙상 시각 → 기간 시작 12/14(월)
        long sellerOrderId = sellerOrderOf(due);
        assertThat(count("SELECT COUNT(*) FROM settlement_item si JOIN order_item oi ON oi.order_item_id = si.order_item_id "
                + "WHERE oi.seller_order_id = ?", sellerOrderId)).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM settlement_item WHERE seller_order_id = ? AND item_type = 'SHIPPING_FEE'",
                sellerOrderId)).isEqualTo(1);
        assertThat(time("SELECT origin_period_start FROM settlement_item WHERE order_item_id = ?", due))
                .isEqualTo(LocalDateTime.of(2026, 12, 14, 0, 0));

        // V-04: 실행 이력이 DB에 남는다 (spring-boot-starter-batch-jdbc)
        assertThat(count("SELECT COUNT(*) FROM BATCH_JOB_INSTANCE WHERE JOB_NAME = ?",
                PurchaseAutoConfirmJobConfig.JOB_NAME)).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("[POL-29] 같은 targetDate로 다시 시작하면 막히고, 수동 실행(requestedAt)으로 다시 돌려도 이미 확정한 상품은 그대로")
    void sameDateTwice() throws Exception {
        long due = deliveredOrder("2026-12-20 00:00:00", 1)[0];
        LocalDate targetDate = LocalDate.of(2026, 12, 20);
        run(targetDate, null);
        LocalDateTime firstProcessedAt = time("SELECT confirm_processed_at FROM order_item WHERE order_item_id = ?", due);

        assertThatThrownBy(() -> run(targetDate, null)).isInstanceOf(JobInstanceAlreadyCompleteException.class);

        clock.reset("2026-12-20T09:00:00");
        JobExecution manual = run(targetDate, LocalDateTime.of(2026, 12, 20, 9, 0));
        assertThat(manual.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(manual).getWriteCount()).isZero();
        assertThat(time("SELECT confirm_processed_at FROM order_item WHERE order_item_id = ?", due))
                .isEqualTo(firstProcessedAt);
        assertThat(count("SELECT COUNT(*) FROM settlement_item WHERE order_item_id = ?", due)).isEqualTo(1);
    }

    @Test
    @DisplayName("[POL-29, NFR-AVL-01] 한 상품이 실패해도 나머지는 확정되고 Job은 끝난다. 고친 뒤 다시 실행하면 실패한 상품만 처리")
    void failureIsIsolated() throws Exception {
        long broken = deliveredOrder("2026-12-21 00:00:00", 1)[0];
        long healthy = deliveredOrder("2026-12-21 00:00:00", 1)[0];
        // 데이터가 어긋난 상황: 자동 확정 시각은 있는데 판매자별 주문이 배송 완료가 아님 → 이 상품만 실패
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', delivered_at = NULL, delivered_by_type = NULL
                WHERE seller_order_id = ?""", sellerOrderOf(broken));

        JobExecution first = BatchRuns.start(jobOperator, purchaseAutoConfirmJob,
                PurchaseAutoConfirmJobConfig.TARGET_DATE, LocalDate.of(2026, 12, 21));

        assertThat(first.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(first).getWriteCount()).isEqualTo(1);
        assertThat(step(first).getWriteSkipCount()).isEqualTo(1);
        assertThat(itemRow(healthy).get("status")).isEqualTo("CONFIRMED");
        assertThat(itemRow(broken).get("status")).isEqualTo("ORDERED");
        assertThat(count("SELECT COUNT(*) FROM settlement_item WHERE order_item_id = ?", broken)).isZero();

        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'DELIVERED', delivered_at = '2026-12-14 09:00:00', delivered_by_type = 'ADMIN'
                WHERE seller_order_id = ?""", sellerOrderOf(broken));
        JobExecution retry = BatchRuns.start(jobOperator, purchaseAutoConfirmJob,
                PurchaseAutoConfirmJobConfig.TARGET_DATE, LocalDate.of(2026, 12, 21));

        assertThat(step(retry).getWriteCount()).isEqualTo(1);   // 실패했던 상품만
        assertThat(itemRow(broken).get("status")).isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("[POL-28] targetDate 없이 시작하면 InvalidJobParametersException (Job 안에서 오늘을 구하지 않는다)")
    void requiresTargetDate() {
        assertThatThrownBy(() -> jobOperator.start(purchaseAutoConfirmJob, new JobParameters()))
                .isInstanceOf(InvalidJobParametersException.class);
    }

    // =================================================================
    // 도우미
    // =================================================================

    private JobExecution run(LocalDate targetDate, LocalDateTime requestedAt) throws Exception {
        JobParametersBuilder builder = new JobParametersBuilder()
                .addLocalDate(PurchaseAutoConfirmJobConfig.TARGET_DATE, targetDate);
        if (requestedAt != null) {
            builder.addLocalDateTime(PurchaseAutoConfirmJobConfig.REQUESTED_AT, requestedAt);
        }
        return jobOperator.start(purchaseAutoConfirmJob, builder.toJobParameters());
    }

    private static StepExecution step(JobExecution execution) {
        return execution.getStepExecutions().iterator().next();
    }

    /**
     * 배송 완료된 판매자별 주문(배송비 3,000원)과 주문 상품 itemCount개. 자동 확정 예정 시각을 정해 넣는다.
     *
     * @return 주문 상품 ID들
     */
    private long[] deliveredOrder(String autoConfirmAt, int itemCount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261218-auto" + (++orderSeq), 10_000L * itemCount + 3_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000L * itemCount, 3_000);
        long[] items = new long[itemCount];
        for (int i = 0; i < itemCount; i++) {
            items[i] = data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        }
        data.approvePayment(paymentId);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'DELIVERED', courier = 'CJ', tracking_no = '123456789012',
                       shipped_at = '2026-12-10 09:00:00', delivered_at = '2026-12-11 09:00:00', delivered_by_type = 'SELLER'
                WHERE seller_order_id = ?""", sellerOrderId);
        jdbcTemplate.update("UPDATE order_item SET auto_confirm_at = ? WHERE seller_order_id = ?", autoConfirmAt,
                sellerOrderId);
        return items;
    }

    private Map<String, Object> itemRow(long orderItemId) {
        return jdbcTemplate.queryForMap("SELECT status, confirm_type FROM order_item WHERE order_item_id = ?",
                orderItemId);
    }

    private long sellerOrderOf(long orderItemId) {
        return jdbcTemplate.queryForObject("SELECT seller_order_id FROM order_item WHERE order_item_id = ?",
                Long.class, orderItemId);
    }

    private LocalDateTime time(String sql, long id) {
        return jdbcTemplate.queryForObject(sql, LocalDateTime.class, id);
    }

    private int count(String sql, Object arg) {
        return jdbcTemplate.queryForObject(sql, Integer.class, arg);
    }
}