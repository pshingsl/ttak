package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.ShippingAddressRequest;
import com.ttak.order.service.OrderService;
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
import java.util.List;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 내 주문 목록·상세 (FR-ORD-08, api.md 4.8-1, 4.8-2).
 * 핵심: 결제된 주문만 보인다(9-6), 남의 주문은 404, 요율은 응답에 없다.
 */
@IntegrationTest
@Transactional
class OrderQueryControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;
    @Autowired private OrderService orderService;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private String buyerToken;
    private long sellerA;
    private long sellerB;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(TestClockConfiguration.START);
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("querybuyer01");
        buyerToken = tokenOf(buyerId);
        sellerA = data.seller("queryseller01", "8383838301");
        sellerB = data.seller("queryseller02", "8383838302");
    }

    // =================================================================
    // 목록
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-08, 9-6] 결제된 주문만 최신순으로 보인다. 결제창을 닫은 주문(READY)과 거절된 주문(FAILED)은 안 보인다")
    void listShowsPaidOnly() throws Exception {
        long first = approve(order(product(sellerA, "가죽 지갑"), product(sellerB, "머그컵")));   // 10:00
        clock.advance(Duration.ofMinutes(1));
        order(product(sellerA, "결제창 닫은 상품"));                                              // 10:01, READY
        clock.advance(Duration.ofMinutes(1));
        fail(order(product(sellerA, "거절된 상품")));                                              // 10:02, FAILED
        clock.advance(Duration.ofMinutes(1));
        long latest = approve(order(product(sellerA, "벨트")));                                    // 10:03

        myOrders("0", "20")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].paymentId").value(latest))
                .andExpect(jsonPath("$.data.content[0].orderName").value("벨트"))
                .andExpect(jsonPath("$.data.content[1].paymentId").value(first))
                .andExpect(jsonPath("$.data.content[1].orderName").value("가죽 지갑 외 1건"))   // 결제창과 같은 이름
                .andExpect(jsonPath("$.data.content[1].status").value("APPROVED"))
                .andExpect(jsonPath("$.data.content[1].orderedAt").value("2026-12-07T10:00:00"));
    }

    @Test
    @DisplayName("[API 1.5] 쪽 나누기: size=1, page=1이면 두 번째로 최신인 주문. size 101이면 400")
    void paging() throws Exception {
        long older = approve(order(product(sellerA, "지갑")));
        clock.advance(Duration.ofMinutes(1));
        approve(order(product(sellerA, "벨트")));

        myOrders("1", "1")
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].paymentId").value(older))
                .andExpect(jsonPath("$.data.totalPages").value(2));
        myOrders("0", "101").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[FR-ORD-08, 2026-12-24] 진행 상태는 가장 뒤처진 판매자 주문 기준. 배송 완료면 확정할 상품 수도 준다")
    void listShowsProgress() throws Exception {
        // ① 판매자 A·B 모두 발송 전 → 상품 준비 중
        long preparing = approve(order(product(sellerA, "지갑"), product(sellerB, "머그컵")));
        clock.advance(Duration.ofMinutes(1));
        // ② A는 발송, B는 발송 전 → 가장 뒤처진 B 기준이라 여전히 상품 준비 중
        long partlyShipped = approve(order(product(sellerA, "벨트"), product(sellerB, "컵받침")));
        data.markShipped(sellerOrderIds(partlyShipped).get(0), "2026-12-07 12:00:00");
        clock.advance(Duration.ofMinutes(1));
        // ③ 발송 → 배송 중
        long shipping = approve(order(product(sellerA, "필통")));
        data.markShipped(sellerOrderIds(shipping).get(0), "2026-12-07 12:00:00");
        clock.advance(Duration.ofMinutes(1));
        // ④ 한 판매자 상품 2개 배송 완료, 1개만 확정 → 배송 완료(확정할 상품 1개)
        long delivered = approve(order(product(sellerA, "열쇠고리"), product(sellerA, "카드지갑")));
        data.markDelivered(sellerOrderIds(delivered).get(0), "2026-12-08 10:00:00", "2026-12-15 00:00:00");
        confirm(orderItemIds(delivered).get(0));
        clock.advance(Duration.ofMinutes(1));
        // ⑤ 배송 완료 + 모두 확정 → 구매 확정
        long confirmed = approve(order(product(sellerA, "손거울")));
        data.markDelivered(sellerOrderIds(confirmed).get(0), "2026-12-08 10:00:00", "2026-12-15 00:00:00");
        confirm(orderItemIds(confirmed).get(0));

        myOrders("0", "20")                                     // 최신순: ⑤ ④ ③ ② ①
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].paymentId").value(confirmed))
                .andExpect(jsonPath("$.data.content[0].progress").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.content[0].confirmableCount").value(0))
                .andExpect(jsonPath("$.data.content[1].paymentId").value(delivered))
                .andExpect(jsonPath("$.data.content[1].progress").value("DELIVERED"))
                .andExpect(jsonPath("$.data.content[1].confirmableCount").value(1))
                .andExpect(jsonPath("$.data.content[2].paymentId").value(shipping))
                .andExpect(jsonPath("$.data.content[2].progress").value("SHIPPING"))
                .andExpect(jsonPath("$.data.content[3].paymentId").value(partlyShipped))
                .andExpect(jsonPath("$.data.content[3].progress").value("PREPARING"))
                .andExpect(jsonPath("$.data.content[4].paymentId").value(preparing))
                .andExpect(jsonPath("$.data.content[4].progress").value("PREPARING"))
                .andExpect(jsonPath("$.data.content[4].confirmableCount").value(0));
    }

    @Test
    @DisplayName("[NFR-SEC-03] 다른 회원의 주문은 목록에 없다")
    void othersOrdersAreHidden() throws Exception {
        long other = data.member("querybuyer02");
        approve(orderBy(other, product(sellerA, "남의 주문")));

        myOrders("0", "20").andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // =================================================================
    // 상세
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-08] 상세: 판매자별 주문 아래 주문 상품, 배송지. 요율·카테고리는 응답에 없다")
    void detail() throws Exception {
        long paymentId = approve(order(product(sellerA, "가죽 지갑"), product(sellerB, "머그컵")));

        mockMvc.perform(get("/api/orders/{id}", paymentId).header(HttpHeaders.AUTHORIZATION, bearer(buyerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderName").value("가죽 지갑 외 1건"))
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.shippingAddress.zipCode").value("01234"))
                .andExpect(jsonPath("$.data.sellerOrders.length()").value(2))
                .andExpect(jsonPath("$.data.sellerOrders[0].sellerName").value("주문공방"))
                .andExpect(jsonPath("$.data.sellerOrders[0].status").value("PAID"))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productName").value("가죽 지갑"))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].status").value("ORDERED"))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].feeRateBps").doesNotExist())
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].categoryId").doesNotExist())
                .andExpect(jsonPath("$.data.sellerOrders[1].items[0].productName").value("머그컵"));
    }

    @Test
    @DisplayName("[9-6, API 1.4] 결제되지 않은 주문(READY·FAILED), 남의 주문, 없는 주문의 상세는 모두 404 PAYMENT_NOT_FOUND")
    void detailNotFound() throws Exception {
        long ready = order(product(sellerA, "결제창 닫은 상품"));
        long failed = fail(order(product(sellerA, "거절된 상품")));
        long others = approve(orderBy(data.member("querybuyer03"), product(sellerA, "남의 주문")));

        for (long id : new long[]{ready, failed, others, 999_999_999L}) {
            mockMvc.perform(get("/api/orders/{id}", id).header(HttpHeaders.AUTHORIZATION, bearer(buyerToken)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_FOUND"));
        }
    }

    @Test
    @DisplayName("[API 1.1] 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 도우미: 주문은 실제 OrderService로 만들고, 승인·실패는 DB에 바로 반영한다 (승인 흐름은 9-5 테스트가 확인)
    // =================================================================

    private long product(long sellerId, String name) {
        long productId = data.product(sellerId, 10_000, 3_000, "ON_SALE");
        jdbcTemplate.update("UPDATE product SET name = ? WHERE product_id = ?", name, productId);
        return productId;
    }

    private long order(long... productIds) {
        return orderBy(buyerId, productIds);
    }

    /** 상품마다 장바구니에 1개씩 담고 그 순서대로 주문한다. @return paymentId (READY) */
    private long orderBy(long memberId, long... productIds) {
        List<Long> cartItemIds = new java.util.ArrayList<>();
        for (long productId : productIds) {
            cartItemIds.add(data.cartItem(memberId, productId, 1));
        }
        return orderService.create(memberId, new OrderCreateRequest(cartItemIds,
                new ShippingAddressRequest("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null))).paymentId();
    }

    private long approve(long paymentId) {
        jdbcTemplate.update("""
                UPDATE payment SET status = 'APPROVED', pg_payment_key = ?, approved_at = ? WHERE payment_id = ?""",
                "tgen_query_" + paymentId, OrderTestData.NOW, paymentId);
        jdbcTemplate.update("UPDATE seller_order SET status = 'PAID' WHERE payment_id = ?", paymentId);
        return paymentId;
    }

    private long fail(long paymentId) {
        jdbcTemplate.update("UPDATE payment SET status = 'FAILED', failure_code = 'REJECT_CARD_COMPANY' WHERE payment_id = ?",
                paymentId);
        jdbcTemplate.update("UPDATE seller_order SET status = 'CANCELED' WHERE payment_id = ?", paymentId);
        return paymentId;
    }

    /** 이 결제의 판매자별 주문 ID (만든 순서) */
    private List<Long> sellerOrderIds(long paymentId) {
        return jdbcTemplate.queryForList(
                "SELECT seller_order_id FROM seller_order WHERE payment_id = ? ORDER BY seller_order_id", Long.class, paymentId);
    }

    /** 이 결제의 주문 상품 ID (주문한 순서) */
    private List<Long> orderItemIds(long paymentId) {
        return jdbcTemplate.queryForList("""
                SELECT oi.order_item_id FROM order_item oi
                JOIN seller_order so ON so.seller_order_id = oi.seller_order_id
                WHERE so.payment_id = ? ORDER BY oi.order_item_id""", Long.class, paymentId);
    }

    /** 구매자 확정 상태로 (ck_order_item_confirmed: 확정 시각·처리 시각·방식). 확정 흐름은 4.11 테스트가 확인 */
    private void confirm(long orderItemId) {
        jdbcTemplate.update("""
                UPDATE order_item SET status = 'CONFIRMED', confirmed_at = ?, confirm_processed_at = ?, confirm_type = 'MANUAL'
                WHERE order_item_id = ?""", "2026-12-09 10:00:00", "2026-12-09 10:00:00", orderItemId);
    }

    private ResultActions myOrders(String page, String size) throws Exception {
        return mockMvc.perform(get("/api/orders").param("page", page).param("size", size)
                .header(HttpHeaders.AUTHORIZATION, bearer(buyerToken)));
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}