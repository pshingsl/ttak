package com.ttak.order.controller;

import com.jayway.jsonpath.JsonPath;
import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 주문 생성을 Security부터 DB까지 확인한다 (FR-ORD-02, 03, 04, 05, 09, api.md 4.7).
 * 핵심: 금액은 지금 가격으로 서버가 계산, 요율은 주문 시점 값을 복사, 검사가 하나라도 실패하면 아무것도 저장되지 않음.
 */
@IntegrationTest
@Transactional
class OrderControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private String buyerToken;
    private long sellerA;
    private long sellerB;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(TestClockConfiguration.START);   // 2026-12-07 10:00 (다른 테스트가 시계를 옮겼을 수 있어서)
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("orderapibuyer01");
        buyerToken = tokenOf(buyerId);
        sellerA = data.seller("orderapiseller01", "7070707001");
        sellerB = data.seller("orderapiseller02", "7070707002");
    }

    // =================================================================
    // 성공
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-02, 03, 04] 결제 1건·판매자별 주문 2건·주문 상품 3건을 만들고, 금액은 서버가 계산한다")
    void createOrder() throws Exception {
        // given: A 지갑 10,000×2(배송비 3,000), A 벨트 5,000×1(2,500), B 컵 8,000×1(무료)
        long wallet = data.product(sellerA, 10_000, 3_000, "ON_SALE");
        long belt = data.product(sellerA, 5_000, 2_500, "ON_SALE");
        long cup = data.product(sellerB, 8_000, 0, "ON_SALE");
        long c1 = data.cartItem(buyerId, wallet, 2);
        long c2 = data.cartItem(buyerId, belt, 1);
        long c3 = data.cartItem(buyerId, cup, 1);

        // when
        MvcResult result = order(buyerToken, List.of(c1, c2, c3), "010-1234-5678", "01234")
                .andExpect(status().isCreated())
                // A = 25,000 + 3,000, B = 8,000 + 0
                .andExpect(jsonPath("$.data.totalAmount").value(36_000))
                .andExpect(jsonPath("$.data.orderName").value("주문 테스트 상품 외 2건"))
                .andExpect(jsonPath("$.data.orderNo").value(matchesPattern("^ORD-20261207-[0-9a-f]{32}$")))
                .andExpect(jsonPath("$.data.sellerOrders.length()").value(2))
                .andExpect(jsonPath("$.data.sellerOrders[0].itemAmount").value(25_000))
                .andExpect(jsonPath("$.data.sellerOrders[0].shippingFee").value(3_000))
                .andExpect(jsonPath("$.data.sellerOrders[1].shippingFee").value(0))
                .andReturn();
        long paymentId = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.paymentId")).longValue();

        // then: 결제
        Map<String, Object> payment = jdbcTemplate.queryForMap(
                "SELECT status, total_amount, receiver_phone, address_detail FROM payment WHERE payment_id = ?", paymentId);
        assertThat(payment.get("status")).isEqualTo("READY");
        assertThat(((Number) payment.get("total_amount")).longValue()).isEqualTo(36_000L);
        assertThat(payment.get("receiver_phone")).isEqualTo("01012345678");   // 하이픈을 지우고 저장
        assertThat(payment.get("address_detail")).isEqualTo("101호");

        // then: 판매자별 주문 (결제 전 상태)
        assertThat(jdbcTemplate.queryForList(
                "SELECT status FROM seller_order WHERE payment_id = ?", String.class, paymentId))
                .containsExactly("PAYMENT_PENDING", "PAYMENT_PENDING");

        // then: 주문 상품. 주문 시점 이름·가격·카테고리·요율·판매자를 복사했다 (POL-05)
        Map<String, Object> walletItem = jdbcTemplate.queryForMap("""
                SELECT oi.seller_id, oi.unit_price, oi.quantity, oi.amount, oi.category_id, oi.fee_rate_bps, oi.status
                FROM order_item oi JOIN seller_order so ON so.seller_order_id = oi.seller_order_id
                WHERE so.payment_id = ? AND oi.product_id = ?""", paymentId, wallet);
        assertThat(((Number) walletItem.get("seller_id")).longValue()).isEqualTo(sellerA);
        assertThat(((Number) walletItem.get("unit_price")).longValue()).isEqualTo(10_000L);
        assertThat(((Number) walletItem.get("amount")).longValue()).isEqualTo(20_000L);
        assertThat(((Number) walletItem.get("category_id")).longValue()).isEqualTo(1L);
        assertThat(((Number) walletItem.get("fee_rate_bps")).intValue()).isEqualTo(1200);   // 의류 초기 요율 (V6)
        assertThat(walletItem.get("status")).isEqualTo("ORDERED");

        // then: 장바구니는 그대로 (결제 승인 때 지운다, api.md 4.8)
        assertThat(cartCount(buyerId)).isEqualTo(3);
    }

    @Test
    @DisplayName("[FR-ORD-04] 담은 뒤 가격이 바뀌면 지금 가격으로 계산한다")
    void usesCurrentPrice() throws Exception {
        long wallet = data.product(sellerA, 10_000, 3_000, "ON_SALE");
        long c1 = data.cartItem(buyerId, wallet, 1);
        jdbcTemplate.update("UPDATE product SET price = 12000 WHERE product_id = ?", wallet);

        order(buyerToken, List.of(c1), "01012345678", "01234")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalAmount").value(15_000));
    }

    @Test
    @DisplayName("[POL-05, FR-ORD-03] 주문 시각에 유효한 카테고리 요율을 복사한다")
    void copiesFeeRateAtOrderTime() throws Exception {
        // given: 식품 상품. 초기 800(2026-01-01)보다 늦게 시작한 900(2026-11-30)이 지금(12-07) 유효하다
        jdbcTemplate.update("""
                INSERT INTO fee_rate (category_id, rate_bps, valid_from, status, created_by, created_at)
                VALUES (2, 900, '2026-11-30 00:00:00', 'ACTIVE', NULL, ?)""", OrderTestData.NOW);
        long bread = data.product(sellerA, 5_000, 3_000, "ON_SALE");
        jdbcTemplate.update("UPDATE product SET category_id = 2 WHERE product_id = ?", bread);
        long c1 = data.cartItem(buyerId, bread, 1);

        // when
        order(buyerToken, List.of(c1), "01012345678", "01234").andExpect(status().isCreated());

        // then
        Map<String, Object> item = jdbcTemplate.queryForMap(
                "SELECT category_id, fee_rate_bps FROM order_item WHERE product_id = ?", bread);
        assertThat(((Number) item.get("category_id")).longValue()).isEqualTo(2L);
        assertThat(((Number) item.get("fee_rate_bps")).intValue()).isEqualTo(900);
    }

    // =================================================================
    // 실패: 아무것도 저장되지 않는다
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-09, POL-38] 자기 상품이 들어 있으면 409 SELF_PURCHASE_NOT_ALLOWED, 아무것도 만들지 않는다")
    void selfPurchaseRejected() throws Exception {
        // given: 판매자 A가 구매자로서 자기 상품을 담은 상태 (장바구니 검사를 거치지 않고 DB에 바로 넣음)
        long sellerMember = data.memberIdOfSeller(sellerA);
        long own = data.product(sellerA);
        long others = data.product(sellerB);
        long c1 = data.cartItem(sellerMember, others, 1);
        long c2 = data.cartItem(sellerMember, own, 1);

        order(tokenOf(sellerMember), List.of(c1, c2), "01012345678", "01234")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELF_PURCHASE_NOT_ALLOWED"));

        assertThat(paymentCount(sellerMember)).isZero();
    }

    @Test
    @DisplayName("[9-3] 판매 중지된 상품이나 승인 상태가 아닌 판매자의 상품이 들어 있으면 409 PRODUCT_NOT_ON_SALE")
    void notOnSaleRejected() throws Exception {
        long wallet = data.product(sellerA);
        long belt = data.product(sellerA);
        long cup = data.product(sellerB);
        long c1 = data.cartItem(buyerId, wallet, 1);
        long c2 = data.cartItem(buyerId, belt, 1);
        long c3 = data.cartItem(buyerId, cup, 1);

        jdbcTemplate.update("UPDATE product SET status = 'STOPPED' WHERE product_id = ?", belt);
        order(buyerToken, List.of(c1, c2), "01012345678", "01234")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_ON_SALE"));

        jdbcTemplate.update("UPDATE seller SET status = 'STOPPED' WHERE seller_id = ?", sellerB);
        order(buyerToken, List.of(c1, c3), "01012345678", "01234")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_ON_SALE"));

        assertThat(paymentCount(buyerId)).isZero();
    }

    @Test
    @DisplayName("[API 1.4] 남의 장바구니 줄이나 없는 줄이 들어 있으면 404 CART_ITEM_NOT_FOUND")
    void othersCartItemIs404() throws Exception {
        long wallet = data.product(sellerA);
        long mine = data.cartItem(buyerId, wallet, 1);
        long others = data.cartItem(data.member("orderapibuyer02"), wallet, 1);

        order(buyerToken, List.of(mine, others), "01012345678", "01234")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CART_ITEM_NOT_FOUND"));
        order(buyerToken, List.of(mine, 999_999_999L), "01012345678", "01234")
                .andExpect(status().isNotFound());

        assertThat(paymentCount(buyerId)).isZero();
    }

    @Test
    @DisplayName("[S-08] 장바구니 항목이 0개, 51개, 같은 항목 두 번이면 400 (fields: cartItemIds)")
    void cartItemIdsValidation() throws Exception {
        long c1 = data.cartItem(buyerId, data.product(sellerA), 1);
        List<Long> fiftyOne = new ArrayList<>();
        for (long i = 1; i <= 51; i++) {
            fiftyOne.add(i);
        }

        for (List<Long> ids : List.of(List.<Long>of(), fiftyOne, List.of(c1, c1))) {
            order(buyerToken, ids, "01012345678", "01234")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.fields[0].field").value("cartItemIds"));
        }
        assertThat(paymentCount(buyerId)).isZero();
    }

    @Test
    @DisplayName("[9-3] 우편번호가 5자리가 아니거나 전화번호에 글자가 있으면 400 (fields: shippingAddress.xxx)")
    void addressValidation() throws Exception {
        long c1 = data.cartItem(buyerId, data.product(sellerA), 1);

        order(buyerToken, List.of(c1), "01012345678", "1234")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("shippingAddress.zipCode"));
        order(buyerToken, List.of(c1), "010-abcd-5678", "01234")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("shippingAddress.phone"));
    }

    @Test
    @DisplayName("[API 1.1] 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body(List.of(1L), "01012345678", "01234")))
                .andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }

    private ResultActions order(String token, List<Long> cartItemIds, String phone, String zipCode) throws Exception {
        return mockMvc.perform(post("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(cartItemIds, phone, zipCode)));
    }

    /** 이름·주소는 가짜 값 (conventions.md 16장) */
    private static String body(List<Long> cartItemIds, String phone, String zipCode) {
        return """
                {"cartItemIds": %s,
                 "shippingAddress": {"receiver": "홍길동", "phone": "%s", "zipCode": "%s",
                                     "address": "서울시 테스트구 가짜로 1", "addressDetail": "101호"}}
                """.formatted(cartItemIds.toString(), phone, zipCode);
    }

    private int paymentCount(long memberId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payment WHERE member_id = ?", Integer.class, memberId);
    }

    private int cartCount(long memberId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cart_item WHERE member_id = ?", Integer.class, memberId);
    }
}