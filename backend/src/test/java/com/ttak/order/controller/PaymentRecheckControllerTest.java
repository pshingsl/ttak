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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 결과 모름 결제: 내 주문에 보이기와 다시 확인 (FR-ORD-10, POL-39, api.md 4.8-1~4.8-3, 2026-12-25 결정).
 * P1에는 결제 대사(P2 FR-REC-01)가 없어서, 결제 결과 화면을 떠난 구매자가 스스로 확인할 수 있어야 한다.
 * Toss는 FakePgClient. 값은 모두 가짜.
 */
@IntegrationTest
@Transactional
class PaymentRecheckControllerTest {

    private static final String KEY = "tgen_fake_key_recheck";

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;
    @Autowired private FakePgClient pg;
    @Autowired private OrderService orderService;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private String buyerToken;
    private long sellerId;
    private OrderCreateResponse order;   // 지갑 10,000 × 2 + 배송비 3,000 = 23,000

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(TestClockConfiguration.START);
        pg.reset();

        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("recheckbuyer01");
        buyerToken = tokenOf(buyerId);
        sellerId = data.seller("recheckseller01", "8484848401");
        order = newOrder();
    }

    // =================================================================
    // 내 주문에 보이기
    // =================================================================

    @Test
    @DisplayName("[2026-12-25] 승인 응답이 없어 결과 모름이 된 결제는 목록·상세에 보인다. 진행 상태는 PAYMENT_CHECKING")
    void unknownResultIsVisible() throws Exception {
        leaveUnknown(order);

        myOrders()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].paymentId").value(order.paymentId()))
                .andExpect(jsonPath("$.data.content[0].status").value("READY"))
                .andExpect(jsonPath("$.data.content[0].progress").value("PAYMENT_CHECKING"))
                .andExpect(jsonPath("$.data.content[0].confirmableCount").value(0));

        myOrder(order.paymentId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andExpect(jsonPath("$.data.sellerOrders[0].status").value("PAYMENT_PENDING"));
    }

    @Test
    @DisplayName("[2026-12-25] 결제창을 닫은 READY(키 없음)는 여전히 안 보인다 (목록 0건, 상세 404)")
    void closedWindowStaysHidden() throws Exception {
        myOrders().andExpect(jsonPath("$.data.totalElements").value(0));
        myOrder(order.paymentId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[NFR-SEC] 남의 결과 모름 결제는 내 목록에 보이지 않는다 (SQL의 OR 괄호 확인)")
    void othersUnknownStaysHidden() throws Exception {
        leaveUnknown(order);
        String otherToken = tokenOf(data.member("recheckother02"));

        mockMvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // =================================================================
    // 다시 확인
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-10] 다시 확인: Toss에서 이미 승인돼 있으면 승인을 다시 부르지 않고 우리 쪽만 승인 처리")
    void recheckFindsApproved() throws Exception {
        leaveUnknown(order);
        pg.willFind(new PgPayment(KEY, order.orderNo(), PgPaymentStatus.APPROVED, Money.of(order.totalAmount()),
                FakePgClient.APPROVED_AT));

        recheck(order.paymentId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.totalAmount").value(23_000));

        assertThat(paymentStatus(order.paymentId())).isEqualTo("APPROVED");
        assertThat(sellerOrderStatuses(order.paymentId())).containsOnly("PAID");
        assertThat(pg.lookupCount()).isEqualTo(1);
        assertThat(pg.confirmCount()).isEqualTo(1);   // 처음 요청의 한 번뿐
        myOrders().andExpect(jsonPath("$.data.content[0].progress").value("PREPARING"));
    }

    @Test
    @DisplayName("[FR-ORD-10] 다시 확인: Toss에서 아직 승인 전이면 저장된 키로 승인을 요청한다")
    void recheckRequestsApproval() throws Exception {
        leaveUnknown(order);
        pg.willFind(new PgPayment(KEY, order.orderNo(), PgPaymentStatus.PENDING, Money.of(order.totalAmount()), null));
        pg.willApprove();

        recheck(order.paymentId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertThat(pg.confirmCount()).isEqualTo(2);
        assertThat(paymentStatus(order.paymentId())).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("[POL-39] 다시 확인: 조회도 응답이 없으면 502 PG_TIMEOUT, 결제는 그대로 결과 모름")
    void recheckStillUnknown() throws Exception {
        leaveUnknown(order);
        pg.willNotRespondToLookup();

        recheck(order.paymentId())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_TIMEOUT"));

        assertThat(paymentStatus(order.paymentId())).isEqualTo("READY");
        myOrders().andExpect(jsonPath("$.data.content[0].progress").value("PAYMENT_CHECKING"));
    }

    @Test
    @DisplayName("[S-01] 다시 확인: Toss에 그 결제가 없으면 실패 처리(502 PG_APPROVAL_FAILED)하고 목록에서 사라진다")
    void recheckFindsNothing() throws Exception {
        leaveUnknown(order);
        // willFind를 부르지 않으면 FakePgClient 조회는 "없음"

        recheck(order.paymentId())
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error.code").value("PG_APPROVAL_FAILED"));

        assertThat(paymentStatus(order.paymentId())).isEqualTo("FAILED");
        myOrders().andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("[FR-ORD-05] 이미 승인된 결제를 다시 확인하면 Toss를 부르지 않고 같은 결과")
    void recheckApprovedIsIdempotent() throws Exception {
        pg.willApprove();
        confirm(order, KEY).andExpect(status().isOk());

        recheck(order.paymentId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertThat(pg.lookupCount()).isZero();
        assertThat(pg.confirmCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("[FR-ORD-10] 결제창을 닫은 READY(키 없음)는 확인할 것이 없어 409 PAYMENT_NOT_CHECKABLE, Toss를 부르지 않는다")
    void recheckWithoutKey() throws Exception {
        recheck(order.paymentId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_CHECKABLE"));

        assertThat(pg.lookupCount()).isZero();
    }

    @Test
    @DisplayName("[NFR-SEC] 남의 결제는 404 PAYMENT_NOT_FOUND (있는지도 알려주지 않음)")
    void recheckOthersPayment() throws Exception {
        leaveUnknown(order);
        String otherToken = tokenOf(data.member("recheckother01"));

        mockMvc.perform(post("/api/payments/{paymentId}/recheck", order.paymentId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_NOT_FOUND"));
        assertThat(pg.lookupCount()).isZero();
    }

    // =================================================================

    private OrderCreateResponse newOrder() {
        long cartItemId = data.cartItem(buyerId, data.product(sellerId, 10_000, 3_000, "ON_SALE"), 2);
        return orderService.create(buyerId, new OrderCreateRequest(List.of(cartItemId),
                new ShippingAddressRequest("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null)));
    }

    /** 승인 요청에 Toss가 응답하지 않음 → READY + 키 저장 (결과 모름, POL-39) */
    private void leaveUnknown(OrderCreateResponse target) throws Exception {
        pg.willNotRespond();
        confirm(target, KEY).andExpect(status().isBadGateway());
        assertThat(paymentStatus(target.paymentId())).isEqualTo("READY");
    }

    private ResultActions confirm(OrderCreateResponse target, String paymentKey) throws Exception {
        return mockMvc.perform(post("/api/payments/confirm")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderNo": "%s", "paymentKey": "%s", "amount": %d}
                        """.formatted(target.orderNo(), paymentKey, target.totalAmount())));
    }

    private ResultActions recheck(long paymentId) throws Exception {
        return mockMvc.perform(post("/api/payments/{paymentId}/recheck", paymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken));
    }

    private ResultActions myOrders() throws Exception {
        return mockMvc.perform(get("/api/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken));
    }

    private ResultActions myOrder(long paymentId) throws Exception {
        return mockMvc.perform(get("/api/orders/{paymentId}", paymentId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken));
    }

    private String paymentStatus(long paymentId) {
        return jdbcTemplate.queryForObject("SELECT status FROM payment WHERE payment_id = ?", String.class, paymentId);
    }

    private List<String> sellerOrderStatuses(long paymentId) {
        return jdbcTemplate.queryForList("SELECT status FROM seller_order WHERE payment_id = ?", String.class, paymentId);
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }
}
