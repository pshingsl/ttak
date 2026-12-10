package com.ttak.order;

import com.ttak.ConcurrentCalls;
import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.time.TestClock;
import com.ttak.order.batch.PurchaseAutoConfirmJobConfig;
import com.ttak.order.domain.Courier;
import com.ttak.order.service.OrderItemConfirmService;
import com.ttak.order.service.SellerOrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static com.ttak.ConcurrentCalls.OK;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * #10 동시성 (10-6). 10-2 ~ 10-5의 잠금(FOR UPDATE)과 "다시 요청은 200" 규칙이 진짜로 동시에 와도 지켜지는지.
 * @Transactional 테스트는 스레드 하나라 동시 상황을 만들 수 없어서, 이 클래스는 진짜로 커밋하고 @AfterEach에서 지운다.
 *
 * 공통으로 확인하는 것
 *  1. 결과가 하나로 정해진다 (두 번 처리되지 않음, 기록·정산 항목이 늘지 않음)
 *  2. 교착(데드락)·잠금 시간 초과가 없다 → 결과에 OK나 정한 에러 코드 말고 예외 이름이 나오면 실패
 *
 * 서비스를 직접 부른다: 잠금과 트랜잭션은 서비스 경계에 있고, HTTP·권한은 각 컨트롤러 테스트가 이미 확인했다.
 */
@IntegrationTest
class OrderFlowConcurrencyTest {

    private static final int THREADS = 8;   // HikariCP 연결 10개보다 적게 (ConcurrentCalls 주석)
    private static final String BUYER = "racebuyer01";
    private static final String SELLER = "raceseller01";
    private static final String ADMIN = "raceadmin01";

    @Autowired private SellerOrderService sellerOrderService;
    @Autowired private OrderItemConfirmService orderItemConfirmService;
    @Autowired private JobOperator jobOperator;
    @Autowired private Job purchaseAutoConfirmJob;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private OrderTestData data;
    private long buyerId;
    private long sellerId;
    private long adminId;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        clock.reset("2026-12-11T10:00:00");   // 발송 12/10 09:00 기준 24시간 지남 (판매자 배송 완료 가능)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member(BUYER);
        sellerId = data.seller(SELLER, "9292929201");
        Admin admin = Admin.create(ADMIN, "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "동시관리자", LocalDateTime.of(2026, 12, 7, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    @AfterEach
    void cleanUp() {
        // 외래 키 순서: 작업 기록 → 관리자, 정산 항목 → 주문 상품 → 판매자별 주문 → 결제 → 상품 → 판매자 → 회원
        jdbcTemplate.update("DELETE FROM admin_audit_log WHERE admin_id = ?", adminId);
        jdbcTemplate.update("DELETE FROM admin WHERE admin_id = ?", adminId);
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", BUYER, SELLER);
    }

    // =================================================================
    // 발송 (10-2)
    // =================================================================

    @Test
    @DisplayName("[10-2] 같은 송장으로 동시에 8번 발송 → 모두 200, 발송은 한 번 (발송 시각 하나)")
    void sameShipmentTogether() throws Exception {
        long sellerOrderId = paidOrder(1);

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> sellerOrderService.ship(sellerId, sellerOrderId, Courier.CJ, "123456789012"));

        assertThat(outcomes).containsOnly(OK);
        assertThat(sellerOrder(sellerOrderId).get("status")).isEqualTo("SHIPPED");
    }

    @Test
    @DisplayName("[10-2] 서로 다른 송장으로 동시에 8번 발송 → 1번만 200, 나머지는 409, 저장된 송장은 이긴 요청의 것")
    void differentShipmentsTogether() throws Exception {
        long sellerOrderId = paidOrder(1);

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> sellerOrderService.ship(sellerId, sellerOrderId, Courier.CJ, "12345678901" + i));

        assertThat(outcomes).filteredOn(OK::equals).hasSize(1);
        assertThat(outcomes).filteredOn(o -> !OK.equals(o)).hasSize(THREADS - 1).containsOnly("SELLER_ORDER_NOT_PAID");
        String saved = (String) sellerOrder(sellerOrderId).get("tracking_no");
        assertThat(saved).isEqualTo("12345678901" + outcomes.indexOf(OK));
    }

    // =================================================================
    // 배송 완료 (10-3)
    // =================================================================

    @Test
    @DisplayName("[10-3] 판매자 4번·관리자 4번이 동시에 배송 완료 → 모두 200, 처리는 한 번, 작업 기록은 관리자가 이겼을 때만 1건")
    void sellerAndAdminDeliverTogether() throws Exception {
        long sellerOrderId = paidOrder(2);
        data.markShipped(sellerOrderId, "2026-12-10 09:00:00");

        List<String> outcomes = ConcurrentCalls.run(THREADS, i -> () -> i % 2 == 0
                ? sellerOrderService.deliverBySeller(sellerId, sellerOrderId)
                : sellerOrderService.deliverByAdmin(adminId, sellerOrderId));

        assertThat(outcomes).containsOnly(OK);
        Map<String, Object> row = sellerOrder(sellerOrderId);
        assertThat(row.get("status")).isEqualTo("DELIVERED");
        int auditLogs = count("SELECT COUNT(*) FROM admin_audit_log WHERE target_type = 'SELLER_ORDER' AND target_id = ?",
                sellerOrderId);
        assertThat(auditLogs).isEqualTo("ADMIN".equals(row.get("delivered_by_type")) ? 1 : 0);
        assertThat(jdbcTemplate.queryForList("SELECT auto_confirm_at FROM order_item WHERE seller_order_id = ?",
                LocalDateTime.class, sellerOrderId))
                .hasSize(2).containsOnly(LocalDateTime.of(2026, 12, 18, 0, 0));   // 12/11 + 7일
    }

    // =================================================================
    // 구매 확정 (10-4, 10-5)
    // =================================================================

    @Test
    @DisplayName("[POL-07] 같은 판매자별 주문의 상품 8개를 동시에 확정 → 모두 200, 판매 항목 8개, 배송비 항목은 1개 (교착 없음)")
    void manyItemsOfOneOrderTogether() throws Exception {
        long[] items = deliveredItems(THREADS, "2026-12-18 00:00:00");

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> orderItemConfirmService.confirmByBuyer(buyerId, items[i]));

        assertThat(outcomes).containsOnly(OK);
        long sellerOrderId = sellerOrderOf(items[0]);
        assertThat(saleItems(sellerOrderId)).isEqualTo(THREADS);
        assertThat(shippingItems(sellerOrderId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[10-4] 같은 상품을 동시에 8번 확정 → 모두 200, 판매 항목 1개, 배송비 항목 1개")
    void sameItemTogether() throws Exception {
        long item = deliveredItems(1, "2026-12-18 00:00:00")[0];

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> orderItemConfirmService.confirmByBuyer(buyerId, item));

        assertThat(outcomes).containsOnly(OK);
        long sellerOrderId = sellerOrderOf(item);
        assertThat(saleItems(sellerOrderId)).isEqualTo(1);
        assertThat(shippingItems(sellerOrderId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[T-21 vs T-22] 구매자 7명의 확정과 자동 확정 배치가 동시에 → 구매자 모두 200, 배치 실패 0, 상품마다 확정 한 번")
    void buyersAndBatchTogether() throws Exception {
        int buyers = THREADS - 1;   // 마지막 스레드는 배치
        long[] items = deliveredItems(buyers, "2026-12-25 00:00:00");
        AtomicReference<JobExecution> job = new AtomicReference<>();

        List<String> outcomes = ConcurrentCalls.run(THREADS, i -> () -> {
            if (i == buyers) {
                // 배치 실행 이력(BATCH_*)은 테스트끼리 남으므로, 다른 테스트가 쓰지 않는 날짜를 쓴다
                job.set(jobOperator.start(purchaseAutoConfirmJob, new JobParametersBuilder()
                        .addLocalDate(PurchaseAutoConfirmJobConfig.TARGET_DATE, LocalDate.of(2026, 12, 25))
                        .toJobParameters()));
                return null;
            }
            return orderItemConfirmService.confirmByBuyer(buyerId, items[i]);
        });

        assertThat(outcomes).containsOnly(OK);
        assertThat(job.get().getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(job.get().getStepExecutions().iterator().next().getWriteSkipCount()).isZero();   // 배치 쪽 실패 없음

        long sellerOrderId = sellerOrderOf(items[0]);
        assertThat(count("SELECT COUNT(*) FROM order_item WHERE seller_order_id = ? AND status = 'CONFIRMED'",
                sellerOrderId)).isEqualTo(buyers);
        assertThat(saleItems(sellerOrderId)).isEqualTo(buyers);   // 구매자와 배치가 같은 상품을 둘 다 처리하지 않음
        assertThat(shippingItems(sellerOrderId)).isEqualTo(1);
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 결제 완료(PAID) 판매자별 주문 하나 (배송비 3,000원, 상품 itemCount개) */
    private long paidOrder(int itemCount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261211-race" + (++orderSeq), 10_000L * itemCount + 3_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000L * itemCount, 3_000);
        for (int i = 0; i < itemCount; i++) {
            data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        }
        data.approvePayment(paymentId);
        return sellerOrderId;
    }

    /** 배송 완료된 판매자별 주문 하나의 주문 상품 ID들 (자동 확정 예정 시각 지정) */
    private long[] deliveredItems(int itemCount, String autoConfirmAt) {
        long sellerOrderId = paidOrder(itemCount);
        data.markDelivered(sellerOrderId, "2026-12-10 09:00:00", autoConfirmAt);
        return jdbcTemplate.queryForList("SELECT order_item_id FROM order_item WHERE seller_order_id = ? ORDER BY order_item_id",
                Long.class, sellerOrderId).stream().mapToLong(Long::longValue).toArray();
    }

    private Map<String, Object> sellerOrder(long sellerOrderId) {
        return jdbcTemplate.queryForMap(
                "SELECT status, tracking_no, delivered_by_type FROM seller_order WHERE seller_order_id = ?", sellerOrderId);
    }

    private long sellerOrderOf(long orderItemId) {
        return jdbcTemplate.queryForObject("SELECT seller_order_id FROM order_item WHERE order_item_id = ?",
                Long.class, orderItemId);
    }

    private int saleItems(long sellerOrderId) {
        return count("SELECT COUNT(*) FROM settlement_item si JOIN order_item oi ON oi.order_item_id = si.order_item_id "
                + "WHERE oi.seller_order_id = ? AND si.item_type = 'SALE'", sellerOrderId);
    }

    private int shippingItems(long sellerOrderId) {
        return count("SELECT COUNT(*) FROM settlement_item WHERE seller_order_id = ? AND item_type = 'SHIPPING_FEE'",
                sellerOrderId);
    }

    private int count(String sql, long arg) {
        return jdbcTemplate.queryForObject(sql, Integer.class, arg);
    }
}