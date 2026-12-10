package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 구매 확정과 정산 항목 (FR-CNF-01, FR-CNF-05, T-21, T-30, api.md 4.11).
 * 핵심: 확정과 정산 항목이 함께 생긴다, 배송비 항목은 판매자별 주문에 하나, 다시 확정은 200이고 항목이 늘지 않는다.
 *
 * 시각: 확정 2026-12-11(금) 10:00 → 정산 기간 시작 2026-12-07(월) 00:00 (WEEKLY, application.yml)
 * 금액: 상품 10,000원, 주문 시점 요율 12% (OrderTestData) → 수수료 1,200, 부가세 0(설정 0%), 정산 8,800
 */
@IntegrationTest
@Transactional
class OrderItemConfirmControllerTest {

    private static final String NOW = "2026-12-11T10:00:00";
    private static final LocalDateTime PERIOD_START = LocalDateTime.of(2026, 12, 7, 0, 0);

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private long sellerId;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(NOW);   // 공유 시계를 먼저 맞춘다 (토큰은 요청마다 만든다, conventions.md)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("cfmbuyer01");
        sellerId = data.seller("cfmseller01", "8989898901");
    }

    // =================================================================
    // 확정과 정산 항목
    // =================================================================

    @Test
    @DisplayName("[T-21, T-30] 확정하면 CONFIRMED(MANUAL)이고, 같은 트랜잭션에서 판매 항목과 배송비 항목이 생긴다")
    void confirmCreatesSettlementItems() throws Exception {
        long[] items = deliveredOrder(3_000, 2);

        confirm(buyerId, items[0])
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderItemId").value(items[0]))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmedAt").value(NOW));

        Map<String, Object> item = jdbcTemplate.queryForMap(
                "SELECT status, confirm_type FROM order_item WHERE order_item_id = ?", items[0]);
        assertThat(item.get("status")).isEqualTo("CONFIRMED");
        assertThat(item.get("confirm_type")).isEqualTo("MANUAL");

        Map<String, Object> sale = saleItem(items[0]);
        assertThat(number(sale, "seller_id")).isEqualTo(sellerId);
        assertThat(number(sale, "sale_amount")).isEqualTo(10_000);
        assertThat(number(sale, "fee_amount")).isEqualTo(1_200);
        assertThat(number(sale, "fee_vat_amount")).isZero();
        assertThat(number(sale, "settle_amount")).isEqualTo(8_800);
        assertThat(number(sale, "fee_rate_bps")).isEqualTo(1_200);
        assertThat(sale.get("status")).isEqualTo("PAYABLE");
        assertThat(times(items[0], "confirmed_at")).isEqualTo(LocalDateTime.parse(NOW));
        assertThat(times(items[0], "origin_period_start")).isEqualTo(PERIOD_START);

        List<Map<String, Object>> shipping = shippingItems(sellerOrderOf(items[0]));
        assertThat(shipping).hasSize(1);
        assertThat(number(shipping.get(0), "sale_amount")).isEqualTo(3_000);
        assertThat(number(shipping.get(0), "settle_amount")).isEqualTo(3_000);
        assertThat(shipping.get(0).get("fee_rate_bps")).isNull();
    }

    @Test
    @DisplayName("[POL-07] 같은 판매자별 주문의 두 번째 상품을 확정하면 판매 항목만 늘고, 배송비 항목은 첫 확정 것 하나 그대로")
    void shippingFeeOnlyOnce() throws Exception {
        long[] items = deliveredOrder(3_000, 2);
        confirm(buyerId, items[0]).andExpect(status().isOk());
        clock.advance(Duration.ofHours(1));

        confirm(buyerId, items[1]).andExpect(status().isOk());

        assertThat(saleItem(items[1])).isNotNull();
        assertThat(shippingItems(sellerOrderOf(items[0]))).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT confirmed_at FROM settlement_item WHERE seller_order_id = ? AND item_type = 'SHIPPING_FEE'""",
                LocalDateTime.class, sellerOrderOf(items[0])))
                .isEqualTo(LocalDateTime.parse(NOW));   // 정산 기준 시각 = 첫 상품의 확정 시각 (POL-07)
    }

    @Test
    @DisplayName("[10-4 결정] 이미 확정한 상품을 다시 확정하면 200, 확정 시각은 처음 값, 정산 항목은 늘지 않는다")
    void confirmAgainIsOk() throws Exception {
        long[] items = deliveredOrder(3_000, 1);
        confirm(buyerId, items[0]).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(10));

        confirm(buyerId, items[0])
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmedAt").value(NOW));

        assertThat(settlementItemCount(sellerOrderOf(items[0]))).isEqualTo(2);   // 판매 1 + 배송비 1
    }

    @Test
    @DisplayName("[10-4 결정] 무료배송(배송비 0원)이면 배송비 항목을 만들지 않는다")
    void freeShippingHasNoShippingItem() throws Exception {
        long[] items = deliveredOrder(0, 1);

        confirm(buyerId, items[0]).andExpect(status().isOk());

        assertThat(saleItem(items[0])).isNotNull();
        assertThat(shippingItems(sellerOrderOf(items[0]))).isEmpty();
    }

    @Test
    @DisplayName("[POL-04, POL-05] 수수료는 주문 상품에 저장된 요율로, 원 미만 버림: 9,999원 × 3, 10% → 2,999")
    void feeUsesStoredRateAndFloors() throws Exception {
        long[] items = deliveredOrder(3_000, 1);
        jdbcTemplate.update("""
                UPDATE order_item SET unit_price = 9999, quantity = 3, amount = 29997, fee_rate_bps = 1000
                WHERE order_item_id = ?""", items[0]);

        confirm(buyerId, items[0]).andExpect(status().isOk());

        Map<String, Object> sale = saleItem(items[0]);
        assertThat(number(sale, "sale_amount")).isEqualTo(29_997);
        assertThat(number(sale, "fee_amount")).isEqualTo(2_999);
        assertThat(number(sale, "settle_amount")).isEqualTo(26_998);
        assertThat(number(sale, "fee_rate_bps")).isEqualTo(1_000);
    }

    // =================================================================
    // 거부
    // =================================================================

    @Test
    @DisplayName("[FR-CNF-01] 배송 완료 전(발송 중)이면 409 ORDER_ITEM_NOT_DELIVERED, 정산 항목 없음")
    void notDelivered() throws Exception {
        long[] items = deliveredOrder(3_000, 1);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', delivered_at = NULL, delivered_by_type = NULL
                WHERE seller_order_id = ?""", sellerOrderOf(items[0]));

        confirm(buyerId, items[0])
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ORDER_ITEM_NOT_DELIVERED"));

        assertThat(settlementItemCount(sellerOrderOf(items[0]))).isZero();
    }

    @Test
    @DisplayName("[API 1.4] 남의 주문 상품과 없는 주문 상품은 404 ORDER_ITEM_NOT_FOUND")
    void othersItemIsNotFound() throws Exception {
        long[] items = deliveredOrder(3_000, 1);
        long otherBuyer = data.member("cfmbuyer02");

        for (long id : new long[]{items[0], 999_999_999L}) {
            confirm(otherBuyer, id)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("ORDER_ITEM_NOT_FOUND"));
        }
        assertThat(settlementItemCount(sellerOrderOf(items[0]))).isZero();
    }

    // =================================================================
    // 도우미
    // =================================================================

    /**
     * 배송 완료(DELIVERED)된 판매자별 주문 하나와 주문 상품 itemCount개 (각 10,000원, 요율 12%).
     * 배송 완료는 10-3 테스트가 확인했다. 여기서는 상태와 칸만 맞춘다 (ck_seller_order_shipped, ck_seller_order_delivered)
     * @return 주문 상품 ID들
     */
    private long[] deliveredOrder(long shippingFee, int itemCount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261211-cfm" + (++orderSeq), 10_000L * itemCount + shippingFee);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000L * itemCount, shippingFee);
        long[] items = new long[itemCount];
        for (int i = 0; i < itemCount; i++) {
            items[i] = data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        }
        data.approvePayment(paymentId);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'DELIVERED', courier = 'CJ', tracking_no = '123456789012',
                       shipped_at = '2026-12-09 09:00:00', delivered_at = '2026-12-10 09:00:00', delivered_by_type = 'SELLER'
                WHERE seller_order_id = ?""", sellerOrderId);
        jdbcTemplate.update("UPDATE order_item SET auto_confirm_at = '2026-12-17 00:00:00' WHERE seller_order_id = ?",
                sellerOrderId);
        return items;
    }

    private long sellerOrderOf(long orderItemId) {
        return jdbcTemplate.queryForObject("SELECT seller_order_id FROM order_item WHERE order_item_id = ?",
                Long.class, orderItemId);
    }

    private Map<String, Object> saleItem(long orderItemId) {
        return jdbcTemplate.queryForMap("""
                SELECT seller_id, sale_amount, fee_amount, fee_vat_amount, settle_amount, fee_rate_bps, status
                FROM settlement_item WHERE order_item_id = ? AND item_type = 'SALE'""", orderItemId);
    }

    /** 시각은 타입을 정해서 읽는다 (queryForMap은 드라이버 설정에 따라 Timestamp로 줄 수 있음) */
    private LocalDateTime times(long orderItemId, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM settlement_item WHERE order_item_id = ? AND item_type = 'SALE'",
                LocalDateTime.class, orderItemId);
    }

    private List<Map<String, Object>> shippingItems(long sellerOrderId) {
        return jdbcTemplate.queryForList("""
                SELECT sale_amount, settle_amount, fee_rate_bps
                FROM settlement_item WHERE seller_order_id = ? AND item_type = 'SHIPPING_FEE'""", sellerOrderId);
    }

    /** 이 판매자별 주문에서 생긴 정산 항목 수 (판매 + 배송비) */
    private int settlementItemCount(long sellerOrderId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM settlement_item si
                LEFT JOIN order_item oi ON oi.order_item_id = si.order_item_id
                WHERE si.seller_order_id = ? OR oi.seller_order_id = ?""", Integer.class, sellerOrderId, sellerOrderId);
    }

    private static long number(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }

    /** 토큰은 요청마다 지금 시계로 만든다 (공유 테스트 시계를 움직이면 setUp의 토큰이 만료됨, 10-3) */
    private ResultActions confirm(long memberId, long orderItemId) throws Exception {
        return mockMvc.perform(post("/api/order-items/{id}/confirm", orderItemId)
                .header(HttpHeaders.AUTHORIZATION,
                        "Bearer " + jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER))));
    }
}