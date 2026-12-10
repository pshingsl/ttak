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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 발송 처리 (FR-DLV-01, T-13, api.md 4.9).
 * 핵심: 결제 완료만 발송된다, 같은 값의 다시 요청은 200이고 값이 바뀌지 않는다, 다른 값은 409, 남의 주문은 404.
 */
@IntegrationTest
@Transactional
class SellerOrderShipControllerTest {

    private static final String SHIP_AT = "2026-12-10T09:00:00";

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private long sellerA;
    private String sellerAToken;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(SHIP_AT);
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("shipbuyer01");
        sellerA = data.seller("shipseller01", "8787878701");
        sellerAToken = tokenOf(data.memberIdOfSeller(sellerA));
    }

    // =================================================================
    // 성공
    // =================================================================

    @Test
    @DisplayName("[T-13] 결제 완료 주문을 발송하면 SHIPPED, 택배사·송장번호·발송 시각(지금)이 저장된다")
    void ship() throws Exception {
        long sellerOrderId = paidOrder(sellerA);

        ship(sellerAToken, sellerOrderId, "CJ", "123456789012")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerOrderId").value(sellerOrderId))
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));

        Map<String, Object> row = row(sellerOrderId);
        assertThat(row.get("status")).isEqualTo("SHIPPED");
        assertThat(row.get("courier")).isEqualTo("CJ");
        assertThat(row.get("tracking_no")).isEqualTo("123456789012");
        assertThat(shippedAt(sellerOrderId)).isEqualTo(LocalDateTime.parse(SHIP_AT));
    }

    @Test
    @DisplayName("[10-2 결정] 송장번호의 하이픈·공백은 지우고 저장한다")
    void normalizesTrackingNo() throws Exception {
        long sellerOrderId = paidOrder(sellerA);

        ship(sellerAToken, sellerOrderId, "EPOST", "1234-5678 90123").andExpect(status().isOk());

        assertThat(row(sellerOrderId).get("tracking_no")).isEqualTo("1234567890123");
    }

    @Test
    @DisplayName("[10-2 결정] 같은 택배사·송장번호로 다시 보내면 200이고, 발송 시각은 처음 값 그대로 (멱등)")
    void sameRequestAgainIsOk() throws Exception {
        long sellerOrderId = paidOrder(sellerA);
        ship(sellerAToken, sellerOrderId, "CJ", "123456789012").andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(5));

        ship(sellerAToken, sellerOrderId, "CJ", "1234-5678-9012")   // 하이픈만 다른 같은 송장
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));

        assertThat(shippedAt(sellerOrderId)).isEqualTo(LocalDateTime.parse(SHIP_AT));
    }

    // =================================================================
    // 거부
    // =================================================================

    @Test
    @DisplayName("[10-2 결정] 발송한 주문에 다른 송장번호·택배사를 보내면 409 SELLER_ORDER_NOT_PAID, 값은 그대로")
    void differentValuesAfterShippedAreRejected() throws Exception {
        long sellerOrderId = paidOrder(sellerA);
        ship(sellerAToken, sellerOrderId, "CJ", "123456789012").andExpect(status().isOk());

        expectNotPaid(ship(sellerAToken, sellerOrderId, "CJ", "999999999999"));
        expectNotPaid(ship(sellerAToken, sellerOrderId, "HANJIN", "123456789012"));

        Map<String, Object> row = row(sellerOrderId);
        assertThat(row.get("courier")).isEqualTo("CJ");
        assertThat(row.get("tracking_no")).isEqualTo("123456789012");
    }

    @Test
    @DisplayName("[T-13] 결제 전(PAYMENT_PENDING)과 결제 실패로 취소된(CANCELED) 주문은 409 SELLER_ORDER_NOT_PAID")
    void notPaidOrdersAreRejected() throws Exception {
        long pending = order(sellerA);                       // 결제창을 닫음
        long canceled = order(sellerA);
        data.failPayment(paymentIdOf(canceled));             // 결제 거절

        expectNotPaid(ship(sellerAToken, pending, "CJ", "123456789012"));
        expectNotPaid(ship(sellerAToken, canceled, "CJ", "123456789012"));
        assertThat(row(pending).get("status")).isEqualTo("PAYMENT_PENDING");
    }

    @Test
    @DisplayName("[API 1.4] 남의 주문과 없는 주문은 모두 404 SELLER_ORDER_NOT_FOUND (구분하지 않음)")
    void othersOrderIsNotFound() throws Exception {
        long sellerB = data.seller("shipseller02", "8787878702");
        long othersOrder = paidOrder(sellerB);

        for (long id : new long[]{othersOrder, 999_999_999L}) {
            ship(sellerAToken, id, "CJ", "123456789012")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_FOUND"));
        }
        assertThat(row(othersOrder).get("status")).isEqualTo("PAID");
    }

    @Test
    @DisplayName("[10-2 결정] 목록에 없는 택배사, 숫자 10~14자리가 아닌 송장번호, 빠진 값은 400 (칸 이름과 함께)")
    void invalidInput() throws Exception {
        long sellerOrderId = paidOrder(sellerA);

        expectInvalid(ship(sellerAToken, sellerOrderId, "DHL", "123456789012"), "courier");
        expectInvalid(ship(sellerAToken, sellerOrderId, "cj", "123456789012"), "courier");      // 소문자도 거부
        expectInvalid(ship(sellerAToken, sellerOrderId, "CJ", "123456789"), "trackingNo");       // 9자리
        expectInvalid(ship(sellerAToken, sellerOrderId, "CJ", "123456789012345"), "trackingNo"); // 15자리
        expectInvalid(ship(sellerAToken, sellerOrderId, "CJ", "12345678901A"), "trackingNo");
        expectInvalid(mockMvc.perform(post("/api/seller/orders/{id}/ship", sellerOrderId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingNo\": \"123456789012\"}")), "courier");

        assertThat(row(sellerOrderId).get("status")).isEqualTo("PAID");
    }

    @Test
    @DisplayName("[A-01] 판매자가 아닌 회원은 403 SELLER_NOT_APPROVED")
    void requiresApprovedSeller() throws Exception {
        long sellerOrderId = paidOrder(sellerA);

        ship(tokenOf(buyerId), sellerOrderId, "CJ", "123456789012")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 결제 대기(READY) 결제에 판매자별 주문 하나(상품 1개). @return 판매자별 주문 ID (PAYMENT_PENDING) */
    private long order(long sellerId) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261210-ship" + (++orderSeq), 13_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000, 3_000);
        data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        return sellerOrderId;
    }

    /** 결제 완료(PAID) 판매자별 주문 */
    private long paidOrder(long sellerId) {
        long sellerOrderId = order(sellerId);
        data.approvePayment(paymentIdOf(sellerOrderId));
        return sellerOrderId;
    }

    private long paymentIdOf(long sellerOrderId) {
        return jdbcTemplate.queryForObject("SELECT payment_id FROM seller_order WHERE seller_order_id = ?",
                Long.class, sellerOrderId);
    }

    private Map<String, Object> row(long sellerOrderId) {
        return jdbcTemplate.queryForMap("""
                SELECT status, courier, tracking_no FROM seller_order WHERE seller_order_id = ?""", sellerOrderId);
    }

    /** 시각은 타입을 정해서 읽는다 (queryForMap은 드라이버 설정에 따라 Timestamp로 줄 수 있음) */
    private LocalDateTime shippedAt(long sellerOrderId) {
        return jdbcTemplate.queryForObject("SELECT shipped_at FROM seller_order WHERE seller_order_id = ?",
                LocalDateTime.class, sellerOrderId);
    }

    private ResultActions ship(String token, long sellerOrderId, String courier, String trackingNo) throws Exception {
        return mockMvc.perform(post("/api/seller/orders/{id}/ship", sellerOrderId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"courier\": \"" + courier + "\", \"trackingNo\": \"" + trackingNo + "\"}"));
    }

    private static void expectNotPaid(ResultActions result) throws Exception {
        result.andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_PAID"));
    }

    private static void expectInvalid(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value(field));
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }
}