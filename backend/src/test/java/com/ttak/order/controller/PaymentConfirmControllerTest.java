package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.common.money.Money;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.order.client.FakePgClient;
import com.ttak.order.domain.PgPayment;
import com.ttak.order.domain.PgPaymentStatus;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.OrderCreateResponse;
import com.ttak.order.dto.ShippingAddressRequest;
import com.ttak.order.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 결제 승인을 Security부터 DB까지 (FR-ORD-04, 05, POL-39, S-01, api.md 4.8). Toss는 FakePgClient.
 * 실패 기록이 "커밋"되는지는 @Transactional 없는 PaymentConfirmCommitTest가 따로 본다 (conventions.md 6장).
 */
@IntegrationTest
@Transactional
class PaymentConfirmControllerTest {

    private static final String KEY = "tgen_fake_key_0001";

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;
    @Autowired private FakePgClient pg;
    @Autowired private OrderService orderService;

    private MockMvc mockMvc;
    private long buyerId;
    private String buyerToken;
    private OrderCreateResponse order;   // 지갑 10,000 × 2 + 배송비 3,000 = 23,000

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(TestClockConfiguration.START);
        pg.reset();   // 모든 통합 테스트가 같은 가짜를 쓴다 (FakePgClient 주석)

        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("paybuyer01");
        buyerToken = tokenOf(buyerId);
        long sellerId = data.seller("payseller01", "8181818101");
        long cartItemId = data.cartItem(buyerId, data.product(sellerId, 10_000, 3_000, "ON_SALE"), 2);
        order = orderService.create(buyerId, new OrderCreateRequest(List.of(cartItemId),
                new ShippingAddressRequest("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null)));
    }

    // =================================================================
    // 성공과 멱등
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-04, T-02, T-11] 승인되면 결제 APPROVED(Toss 승인 시각), 판매자별 주문 PAID, 장바구니에서 빠진다")
    void approve() throws Exception {
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.totalAmount").value(23_000))
                .andExpect(jsonPath("$.data.approvedAt").value("2026-12-07T10:00:05"));

        Map<String, Object> payment = payment();
        assertThat(payment.get("status")).isEqualTo("APPROVED");
        assertThat(payment.get("pg_payment_key")).isEqualTo(KEY);
        assertThat(sellerOrderStatuses()).containsOnly("PAID");
        assertThat(cartCount()).isZero();
        assertThat(pg.confirmCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("[FR-ORD-05] 같은 승인 요청이 두 번 오면 Toss는 한 번만 부르고 같은 결과를 돌려준다")
    void idempotent() throws Exception {
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isOk());

        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertThat(pg.confirmCount()).isEqualTo(1);
    }

    // =================================================================
    // Toss를 부르기 전에 막는 것
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-04] 금액이 다르면 409, Toss를 부르지 않고 키도 저장하지 않는다")
    void amountMismatch() throws Exception {
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount() + 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_AMOUNT_MISMATCH"));

        assertThat(pg.confirmCount()).isZero();
        assertThat(payment().get("pg_payment_key")).isNull();
    }

    @Test
    @DisplayName("[API 1.4] 남의 주문번호로 승인하면 404 PAYMENT_NOT_FOUND")
    void othersPaymentIs404() throws Exception {
        String otherToken = tokenOf(new OrderTestData(jdbcTemplate).member("paybuyer02"));

        confirm(otherToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[9-4 약점 2] 키가 저장된 결제에 다른 키로 요청하면 409, Toss를 부르지 않는다")
    void differentKeyRejected() throws Exception {
        pg.willNotRespond();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isBadGateway());

        confirm(buyerToken, order.orderNo(), "tgen_other_key", order.totalAmount())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_KEY_MISMATCH"));

        assertThat(pg.confirmCount()).isEqualTo(1);
        assertThat(pg.lookupCount()).isZero();
    }

    @Test
    @DisplayName("[9-5] 주문번호 형식이 틀리거나 금액이 0이면 400")
    void validation() throws Exception {
        confirm(buyerToken, "주문번호", KEY, order.totalAmount())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("orderNo"));
        confirm(buyerToken, order.orderNo(), KEY, 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("amount"));
    }

    // =================================================================
    // Toss 거절
    // =================================================================

    @Test
    @DisplayName("[T-03, T-12] Toss가 거절하면 502, 결제 FAILED(코드 저장)·판매자별 주문 CANCELED, 장바구니는 남는다")
    void rejected() throws Exception {
        pg.willReject("REJECT_CARD_COMPANY");

        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_APPROVAL_FAILED"))
                .andExpect(jsonPath("$.error.message").value("결제가 승인되지 않았습니다"));   // Toss 코드는 응답에 없다

        assertThat(payment().get("status")).isEqualTo("FAILED");
        assertThat(payment().get("failure_code")).isEqualTo("REJECT_CARD_COMPANY");
        assertThat(sellerOrderStatuses()).containsOnly("CANCELED");
        assertThat(cartCount()).isEqualTo(1);

        // 다시 요청하면 409. Toss는 다시 부르지 않는다
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_ALREADY_FAILED"));
        assertThat(pg.confirmCount()).isEqualTo(1);
    }

    // =================================================================
    // Toss 응답 없음 → 다시 요청 (POL-39)
    // =================================================================

    @Test
    @DisplayName("[POL-39] 응답이 없으면 502 PG_TIMEOUT, 결제는 READY 그대로이고 키는 저장돼 있다")
    void noResponseKeepsReady() throws Exception {
        pg.willNotRespond();

        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_TIMEOUT"));

        assertThat(payment().get("status")).isEqualTo("READY");
        assertThat(payment().get("pg_payment_key")).isEqualTo(KEY);
        assertThat(sellerOrderStatuses()).containsOnly("PAYMENT_PENDING");
        assertThat(cartCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("[POL-39] 응답 없음 뒤 다시 요청: 조회해서 승인돼 있으면 Toss 승인을 다시 부르지 않고 저장만 한다")
    void retryFindsApproved() throws Exception {
        pg.willNotRespond();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isBadGateway());

        pg.willFind(new PgPayment(KEY, order.orderNo(), PgPaymentStatus.APPROVED,
                Money.of(order.totalAmount()), FakePgClient.APPROVED_AT));
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertThat(pg.lookupCount()).isEqualTo(1);
        assertThat(pg.confirmCount()).isEqualTo(1);   // 첫 요청의 한 번뿐
        assertThat(sellerOrderStatuses()).containsOnly("PAID");
    }

    @Test
    @DisplayName("[POL-39] 응답 없음 뒤 다시 요청: 조회해서 아직 승인 전이면 그때 승인을 요청한다")
    void retryFindsPending() throws Exception {
        pg.willNotRespond();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isBadGateway());

        pg.willFind(new PgPayment(KEY, order.orderNo(), PgPaymentStatus.PENDING, Money.of(order.totalAmount()), null));
        pg.willApprove();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isOk());

        assertThat(pg.confirmCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("[S-01] 조회 결과가 승인이어도 금액이 다르면 승인으로 처리하지 않고 실패 (TTAK_LOOKUP_MISMATCH)")
    void lookupAmountMismatch() throws Exception {
        pg.willNotRespond();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isBadGateway());

        pg.willFind(new PgPayment(KEY, order.orderNo(), PgPaymentStatus.APPROVED,
                Money.of(order.totalAmount() - 1_000), FakePgClient.APPROVED_AT));
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_APPROVAL_FAILED"));

        assertThat(payment().get("status")).isEqualTo("FAILED");
        assertThat(payment().get("failure_code")).isEqualTo("TTAK_LOOKUP_MISMATCH");
        assertThat(sellerOrderStatuses()).containsOnly("CANCELED");
    }

    @Test
    @DisplayName("[POL-39] 다시 요청했는데 조회도 응답이 없으면 그대로 두고 502 PG_TIMEOUT")
    void retryLookupNoResponse() throws Exception {
        pg.willNotRespond();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount()).andExpect(status().isBadGateway());

        pg.willNotRespondToLookup();
        confirm(buyerToken, order.orderNo(), KEY, order.totalAmount())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_TIMEOUT"));

        assertThat(payment().get("status")).isEqualTo("READY");
    }

    // =================================================================

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }

    private ResultActions confirm(String token, String orderNo, String paymentKey, long amount) throws Exception {
        return mockMvc.perform(post("/api/payments/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderNo": "%s", "paymentKey": "%s", "amount": %d}
                        """.formatted(orderNo, paymentKey, amount)));
    }

    private Map<String, Object> payment() {
        return jdbcTemplate.queryForMap(
                "SELECT status, pg_payment_key, failure_code FROM payment WHERE payment_id = ?", order.paymentId());
    }

    private List<String> sellerOrderStatuses() {
        return jdbcTemplate.queryForList(
                "SELECT status FROM seller_order WHERE payment_id = ?", String.class, order.paymentId());
    }

    private int cartCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cart_item WHERE member_id = ?", Integer.class, buyerId);
    }
}